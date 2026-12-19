package com.campusmarketplace.storage;

import com.campusmarketplace.model.BuyerRequest;
import com.campusmarketplace.model.Listing;
import com.campusmarketplace.model.Purchase;
import com.campusmarketplace.model.User;

import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** All the JDBC code. Only this class talks to MySQL. The tables are made by schema.sql. */
public class MySqlStorage {

    private final String url;
    private final String user;
    private final String password;

    /** Reads database config from DB_* env vars, Railway MYSQL* env vars, or db.properties. */
    public MySqlStorage(String fileName) throws IOException {
        Properties props = new Properties();
        File file = new File(fileName);
        if (file.exists()) {
            try (FileReader reader = new FileReader(file)) {
                props.load(reader);
            }
        }
        String railwayHost = env("MYSQLHOST");
        String railwayUrl = null;
        if (railwayHost != null) {
            String railwayPort = env("MYSQLPORT") != null ? env("MYSQLPORT") : "3306";
            String railwayDb = env("MYSQLDATABASE") != null ? env("MYSQLDATABASE") : "railway";
            railwayUrl = "jdbc:mysql://" + railwayHost + ":" + railwayPort + "/" + railwayDb;
        }

        url = firstNonBlank(env("DB_URL"), railwayUrl, props.getProperty("db.url"));
        user = firstNonBlank(env("DB_USER"), env("MYSQLUSER"), props.getProperty("db.user"));
        password = firstNonBlank(env("DB_PASSWORD"), env("MYSQLPASSWORD"), props.getProperty("db.password"));
        if (url == null || user == null || password == null) {
            throw new IOException("Missing database configuration. Set DB_URL/DB_USER/DB_PASSWORD, Railway MYSQL* vars, or provide " + fileName);
        }
    }

    private static String env(String key) {
        String value = System.getenv(key);
        return (value != null && !value.isBlank()) ? value.trim() : null;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    /** Runs one INSERT, UPDATE or DELETE. The values fill the ? marks in order. */
    private void run(Connection con, String sql, Object... values) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                ps.setObject(i + 1, values[i]); // JDBC counts from 1
            }
            ps.executeUpdate();
        }
    }

    // ---- Read (SELECT) ----

    public boolean isEmpty() throws SQLException {
        try {
            return loadUsers().isEmpty();
        } catch (SQLException e) {
            ensureSchema();
            return loadUsers().isEmpty();
        }
    }

    /** Creates tables if they do not exist yet (useful for fresh cloud MySQL instances). */
    private void ensureSchema() throws SQLException {
        String[] statements = {
            "CREATE TABLE IF NOT EXISTS users ("
                + "id VARCHAR(40) PRIMARY KEY, name VARCHAR(100) NOT NULL, email VARCHAR(150) NOT NULL UNIQUE, "
                + "password VARCHAR(100) NOT NULL, phone VARCHAR(30), department VARCHAR(100), "
                + "year VARCHAR(20), mode VARCHAR(10) NOT NULL DEFAULT 'buyer', bio TEXT, "
                + "role VARCHAR(10) NOT NULL DEFAULT 'user', is_blocked BOOLEAN NOT NULL DEFAULT FALSE)",
            "CREATE TABLE IF NOT EXISTS listings ("
                + "id VARCHAR(40) PRIMARY KEY, owner_id VARCHAR(40) NOT NULL, title VARCHAR(150) NOT NULL, "
                + "category VARCHAR(50), price DECIMAL(10,2) NOT NULL CHECK (price >= 0), "
                + "item_condition VARCHAR(30), description TEXT, location VARCHAR(100), "
                + "status VARCHAR(10) NOT NULL DEFAULT 'Available', created_at VARCHAR(30), image_url LONGTEXT, "
                + "FOREIGN KEY (owner_id) REFERENCES users(id))",
            "CREATE TABLE IF NOT EXISTS listing_images ("
                + "listing_id VARCHAR(40) NOT NULL, position INT NOT NULL, url LONGTEXT NOT NULL, "
                + "PRIMARY KEY (listing_id, position), "
                + "FOREIGN KEY (listing_id) REFERENCES listings(id) ON DELETE CASCADE)",
            "CREATE TABLE IF NOT EXISTS buyer_requests ("
                + "id VARCHAR(40) PRIMARY KEY, listing_id VARCHAR(40) NOT NULL, buyer_id VARCHAR(40) NOT NULL, "
                + "message TEXT, offer_price DECIMAL(10,2) NOT NULL, status VARCHAR(10) NOT NULL DEFAULT 'Pending', "
                + "created_at VARCHAR(30), position INT NOT NULL, "
                + "FOREIGN KEY (listing_id) REFERENCES listings(id) ON DELETE CASCADE, "
                + "FOREIGN KEY (buyer_id) REFERENCES users(id))",
            "CREATE TABLE IF NOT EXISTS purchases ("
                + "id VARCHAR(40) PRIMARY KEY, listing_id VARCHAR(40) NOT NULL, title VARCHAR(150) NOT NULL, "
                + "price DECIMAL(10,2) NOT NULL, seller_id VARCHAR(40) NOT NULL, buyer_id VARCHAR(40) NOT NULL, "
                + "purchased_at VARCHAR(30) NOT NULL, image_url LONGTEXT)"
        };
        try (Connection con = connect(); Statement st = con.createStatement()) {
            for (String sql : statements) {
                st.execute(sql);
            }
        }
    }

    public List<User> loadUsers() throws SQLException {
        List<User> users = new ArrayList<>();
        try (Connection con = connect();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM users")) {
            while (rs.next()) { // one row = one User object
                users.add(new User(rs.getString("id"), rs.getString("name"), rs.getString("email"),
                        rs.getString("password"), rs.getString("phone"), rs.getString("department"),
                        rs.getString("year"), rs.getString("mode"), rs.getString("bio"),
                        rs.getString("role"), rs.getBoolean("is_blocked")));
            }
        }
        return users;
    }

    public List<Listing> loadListings() throws SQLException {
        List<Listing> listings = new ArrayList<>();
        try (Connection con = connect();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM listings ORDER BY created_at DESC")) {
            while (rs.next()) {
                Listing listing = new Listing(rs.getString("id"), rs.getString("owner_id"), rs.getString("title"),
                        rs.getString("category"), rs.getDouble("price"), rs.getString("item_condition"),
                        rs.getString("description"), rs.getString("location"), rs.getString("status"),
                        rs.getString("created_at"), rs.getString("image_url"));
                listing.setImages(loadImages(con, listing.getId()));
                listing.setBuyerRequests(loadRequests(con, listing.getId()));
                listings.add(listing);
            }
        }
        return listings;
    }

    private List<String> loadImages(Connection con, String listingId) throws SQLException {
        List<String> images = new ArrayList<>();
        String sql = "SELECT url FROM listing_images WHERE listing_id = ? ORDER BY position";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, listingId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    images.add(rs.getString("url"));
                }
            }
        }
        return images;
    }

    private List<BuyerRequest> loadRequests(Connection con, String listingId) throws SQLException {
        List<BuyerRequest> requests = new ArrayList<>();
        String sql = "SELECT * FROM buyer_requests WHERE listing_id = ? ORDER BY position";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, listingId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    requests.add(new BuyerRequest(rs.getString("id"), rs.getString("buyer_id"),
                            rs.getString("message"), rs.getDouble("offer_price"),
                            rs.getString("status"), rs.getString("created_at")));
                }
            }
        }
        return requests;
    }

    public List<Purchase> loadPurchases() throws SQLException {
        List<Purchase> purchases = new ArrayList<>();
        try (Connection con = connect();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM purchases ORDER BY purchased_at DESC")) {
            while (rs.next()) {
                purchases.add(new Purchase(rs.getString("id"), rs.getString("listing_id"), rs.getString("title"),
                        rs.getDouble("price"), rs.getString("seller_id"), rs.getString("buyer_id"),
                        rs.getString("purchased_at"), rs.getString("image_url")));
            }
        }
        return purchases;
    }

    // ---- Write (INSERT, UPDATE, DELETE) ----

    /** Inserts a new user. If the id is already in the table, updates that row instead. */
    public void saveUser(User u) throws SQLException {
        String sql = "INSERT INTO users (id, name, email, password, phone, department, year, mode, bio, role, is_blocked) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) AS n "
                + "ON DUPLICATE KEY UPDATE name = n.name, phone = n.phone, department = n.department, "
                + "year = n.year, mode = n.mode, bio = n.bio, is_blocked = n.is_blocked";
        try (Connection con = connect()) {
            run(con, sql, u.toRow());
        }
    }

    /**
     * Saves a listing with its photos and buyer requests (3 tables).
     * TRANSACTION: commit() saves all of it together, rollback() cancels all of it if something fails.
     */
    public void saveListing(Listing l) throws SQLException {
        String sql = "INSERT INTO listings (id, owner_id, title, category, price, item_condition, description, "
                + "location, status, created_at, image_url) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) AS n "
                + "ON DUPLICATE KEY UPDATE title = n.title, category = n.category, price = n.price, "
                + "item_condition = n.item_condition, description = n.description, location = n.location, "
                + "status = n.status, image_url = n.image_url";
        try (Connection con = connect()) {
            con.setAutoCommit(false);
            try {
                run(con, sql, l.toRow());

                // Photos and requests: delete the old rows, then insert the current ones
                run(con, "DELETE FROM listing_images WHERE listing_id = ?", l.getId());
                int position = 0;
                for (String image : l.getImages()) {
                    run(con, "INSERT INTO listing_images (listing_id, position, url) VALUES (?, ?, ?)",
                            l.getId(), position++, image);
                }

                run(con, "DELETE FROM buyer_requests WHERE listing_id = ?", l.getId());
                position = 0;
                for (BuyerRequest r : l.getBuyerRequests()) {
                    run(con, "INSERT INTO buyer_requests (id, listing_id, buyer_id, message, offer_price, status, "
                                    + "created_at, position) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                            r.getId(), l.getId(), r.getBuyerId(), r.getMessage(), r.getOfferPrice(),
                            r.getStatus(), r.getCreatedAt(), position++);
                }
                con.commit();
            } catch (SQLException e) {
                con.rollback();
                throw e;
            }
        }
    }

    /** MySQL also deletes its photos and requests (ON DELETE CASCADE in schema.sql). */
    public void deleteListing(String id) throws SQLException {
        try (Connection con = connect()) {
            run(con, "DELETE FROM listings WHERE id = ?", id);
        }
    }

    /** TRANSACTION: marks the listing as Sold and saves the purchase together. */
    public void savePurchase(Purchase p) throws SQLException {
        try (Connection con = connect()) {
            con.setAutoCommit(false);
            try {
                run(con, "UPDATE listings SET status = 'Sold' WHERE id = ?", p.getListingId());
                run(con, "INSERT INTO purchases (id, listing_id, title, price, seller_id, buyer_id, purchased_at, "
                        + "image_url) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", p.toRow());
                con.commit();
            } catch (SQLException e) {
                con.rollback();
                throw e;
            }
        }
    }
}
