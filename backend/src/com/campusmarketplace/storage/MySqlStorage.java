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

    /** Reads database config from env vars (DB_URL, DB_USER, DB_PASSWORD) or db.properties. */
    public MySqlStorage(String fileName) throws IOException {
        Properties props = new Properties();
        File file = new File(fileName);
        if (file.exists()) {
            try (FileReader reader = new FileReader(file)) {
                props.load(reader);
            }
        }
        url = envOrProp("DB_URL", props, "db.url");
        user = envOrProp("DB_USER", props, "db.user");
        password = envOrProp("DB_PASSWORD", props, "db.password");
        if (url == null || user == null || password == null) {
            throw new IOException("Missing database configuration. Set DB_URL, DB_USER, DB_PASSWORD or provide " + fileName);
        }
    }

    private static String envOrProp(String envKey, Properties props, String propKey) {
        String env = System.getenv(envKey);
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        String prop = props.getProperty(propKey);
        return (prop != null && !prop.isBlank()) ? prop.trim() : null;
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
        return loadUsers().isEmpty();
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
