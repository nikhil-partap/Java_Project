# Backend (Java)

This is the REST backend for the Campus Marketplace frontend. It's plain Java 21 with no Maven/Gradle.
We used the JDK's own `com.sun.net.httpserver.HttpServer` for the server and wrote a small JSON
parser/writer ourselves (`http/Json.java`). The only external jar is the MySQL JDBC driver in `lib/`.

Data is kept in collections while the server runs. Every change is also saved to MySQL
(`storage/MySqlStorage.java`), and everything is loaded from MySQL when the server starts.
The tables are created by `schema.sql`, and the login details are in `db.properties`.
On the first run the database is empty, so the backend inserts the demo users and listings
(password `password123` for all of them).

Tables: `users`, `listings`, `listing_images`, `buyer_requests`, `purchases`.

## Running

You need JDK 21 and MySQL. Run `schema.sql` once first (see the main README).

```bat
run.bat
```

or on Mac/Linux/Git Bash:

```sh
./run.sh
```

Both compile `src/` into `out/` and start the server on port 8080. You can pass a different port,
e.g. `run.bat 9090`. Check it at http://localhost:8080/api/health. Ctrl+C stops it (the shutdown
hook closes the thread pool properly).

Without the scripts:

```sh
javac -d out -sourcepath src src/com/campusmarketplace/Main.java
java -cp "out;lib/mysql-connector-j-26.10.0.jar" com.campusmarketplace.Main
```

## Packages

```
src/com/campusmarketplace/
  Main.java      starts the server, thread pool, monitor thread, shutdown hook
  model/         BaseEntity (abstract), User, Listing, BuyerRequest, Purchase
  exception/     ApiException (message + HTTP status: 400, 401, 403, 404, 409)
  service/       MarketplaceService (all the rules), SeedData
  storage/       MySqlStorage (JDBC: saving/loading MySQL tables)
  thread/        MarketplaceMonitorThread (daemon thread)
  http/          Router (routes, error handling), Json
```

A request goes HttpServer (thread pool) -> Router -> MarketplaceService -> MySqlStorage -> MySQL.
If anything throws on the way, the exception comes back up to `Router.handle()` and gets turned into
a JSON error, so we only handle errors in one place.

## API

Bodies are JSON. Errors look like `{"error": "message"}`. The password is never sent back in a user object.

| Method | Path | Body | Returns | Errors |
|---|---|---|---|---|
| GET | `/api/health` | | `{"status":"ok"}` | |
| GET | `/api/state` | | `{users, listings, purchaseHistory}` | |
| POST | `/api/auth/login` | `{email, password}` | user | 401 wrong login, 403 blocked |
| POST | `/api/auth/register` | `{name?, email, password, phone?, department?, year?, bio?}` | user (201) | 400 missing fields, 409 email taken |
| PUT | `/api/users/{id}` | any of `name, phone, department, year, bio, mode` | user | 400 bad mode, 404 |
| POST | `/api/users/{id}/toggle-block` | | user | 404 |
| GET | `/api/listings?category=&search=&sort=` | | listings | sort is `price_asc`, `price_desc` or `newest` |
| POST | `/api/listings` | listing (`ownerId`, `title`, `price` needed) | listing (201) | 400, 403 if owner is blocked, 404 unknown owner |
| PUT | `/api/listings/{id}` | changed fields (not `id`, `ownerId`, `status`) | listing | 400, 404 |
| DELETE | `/api/listings/{id}` | | `{"deleted":true}` | 404 |
| POST | `/api/listings/{id}/requests` | `{buyerId, message, offerPrice}` | listing | 400, 403, 404, 409 if sold |
| POST | `/api/listings/{id}/purchase` | `{buyerId}` (can be `"unknown"`) | purchase | 404, 409 already sold |
| GET | `/api/purchases` | | purchases | |
| GET | `/api/stats` | | counts, revenue, `byCategory`, `monitorThread` etc. | |

Unknown routes give 404. Extra JSON fields are ignored, and the backend makes all ids itself.
If MySQL can't save a change, the answer is a 500 error.

## Where the course topics are

| Topic | Where |
|---|---|
| Classes, constructors, `this` | `model/User.java`, `model/Listing.java` |
| `static` | `BaseEntity.nowIso()`, `SeedData`, `Main.DEFAULT_PORT` |
| Encapsulation | private fields in `model/*`; password only checked inside `User.checkPassword()` |
| Inheritance, abstract class | `BaseEntity` and its 4 subclasses; `ApiException extends Exception` |
| Polymorphism | `toMap()` overridden in each model and called in `Json.writeValue()` |
| Interfaces | `Router implements HttpHandler`, `Listing implements Comparable<Listing>` |
| Strings | `StringBuilder` in `Json.java`; `trim`, `equalsIgnoreCase`, `split` in the service and router |
| Wrapper classes | `Double.parseDouble`, `Integer.parseInt`; autoboxing in `toMap()` |
| Custom exception, throw/throws | `ApiException`, used all over `MarketplaceService` |
| try/catch/finally | `Router.handle()`; multi-catch in `Main.java` |
| try-with-resources | `Router.readBody()`, every JDBC connection in `MySqlStorage` |
| JDBC | `storage/MySqlStorage.java` (DriverManager, PreparedStatement, ResultSet, commit/rollback) |
| File handling | `MySqlStorage` reads `db.properties` with `FileReader` + `Properties` |
| ArrayList, TreeMap, LinkedHashMap, HashMap | lists in the service, `computeStats()`, `toMap()`, `Router.readQuery()` |
| Comparable / Comparator | `Listing.compareTo()`, sorting in `getListings()` |
| Lambda, method reference | shutdown hook in `Main.java`, `Listing::getPrice` in `getListings()` |
| Thread pool | `Main.java` (8 threads for requests) |
| Extending Thread, daemon, sleep, interrupt, volatile | `thread/MarketplaceMonitorThread.java` |
| `synchronized` | public methods of `MarketplaceService`, most important in `purchase()` |

## Trying the race condition

Three buyers try to buy the same item at the same time. Only one should get it, the other two
get `409 This item has already been sold.`

```sh
for b in u2 u3 u5; do
  curl -s -X POST -H "Content-Type: application/json" -d "{\"buyerId\":\"$b\"}" \
       http://localhost:8080/api/listings/l4/purchase & 
done; wait
```

The server log shows which order-pool thread handled each one.
