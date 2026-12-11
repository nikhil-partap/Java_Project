# Campus Marketplace

A buy/sell site for students on campus. One project for three subjects:

- `frontend/` - React + Vite + Redux app (Front End Engineering-II)
- `backend/` - plain Java 21 REST API, no frameworks (Programming in Java)
- `backend/schema.sql` - MySQL database used by the backend through JDBC (DBMS)

The frontend calls the backend at `/api` (Vite forwards it to port 8080). The backend keeps the data in
collections while it runs and saves every change to MySQL.

## What you need

- JDK 21 (`java -version`)
- Node.js 20 or newer (`node -v`)
- MySQL 8 running on localhost:3306

## 1. Set up the database (only once)

```powershell
cd backend
mysql -u root -p -e "source schema.sql"
```

It asks for your MySQL root password, then creates the `campus_marketplace` database, its tables and a
local user `campus_app` for the backend (login details are in `backend/db.properties`).
The demo data is added by the backend the first time it starts.

## 2. Start the backend

```powershell
cd backend
.\run.bat
```

(Mac/Linux: `sh run.sh`.) Wait for `Campus Marketplace backend running on http://localhost:8080/api/health`.

## 3. Start the frontend

```powershell
cd frontend
npm install
npm run dev
```

Open http://localhost:5173. The top bar should say "Backend: online".

## Demo accounts

Password for all of them is `password123`.

- `ananya@campus.edu` - buyer
- `aarav@campus.edu` - seller
- `nikhilpartapsingh@gmail.com` - admin

## Reset the data

Run `schema.sql` again after dropping the database:

```powershell
mysql -u root -p -e "DROP DATABASE campus_marketplace; source schema.sql"
```

## If something doesn't work

- "Could not connect to MySQL": the MySQL service isn't running, or `schema.sql` wasn't run yet.
- "Access denied for user campus_app": run `schema.sql` again as root.
- Top bar says "Backend: offline": the backend terminal isn't running or showed an error.
- "Address already in use": an old backend is still running, close that terminal.
