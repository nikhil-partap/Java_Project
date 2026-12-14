package com.campusmarketplace.storage;

import com.campusmarketplace.model.BuyerRequest;
import com.campusmarketplace.model.Listing;
import com.campusmarketplace.model.Purchase;
import com.campusmarketplace.model.User;

import java.io.FileReader;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * JDBC: saves and loads all marketplace data in MySQL (tables are made by schema.sql).
 * Every write uses a PreparedStatement (no SQL injection). Writes that touch more
 * than one table run inside a transaction (commit / rollback).
 * Methods are synchronized so only one thread writes to the database at a time.
 */
public class MySqlStorage {

    private final String url;
    private final String user;
    private final String password;

    /** Reads db.url, db.user and db.password from a properties file. */
    public MySqlStorage(String propertiesFile) throws IOException {
        Properties props = new Properties();
        try (FileReader reader = new FileReader(propertiesFile)) {
            props.load(reader);
        }
        url = props.getProperty("db.url");
        user = props.getProperty("db.user");
        password = props.getProperty("db.password");
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    /** True when the users table has no rows yet (first run). */
    public synchronized boolean isEmpty() throws SQLException {
        try (Connection con = connect();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
            rs.next();
            return rs.getInt(1) == 0;
        }
    }

    // ------------------------------------------------------------------ load

    public synchronized List<User> loadUsers() throws SQLException {
        List<User> list = new ArrayList<>();
        try (Connection con = connect();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM users")) {
            while (rs.next()) {
                list.add(new User(rs.getString("id"), rs.getString("name"), rs.getString("email"),
                        rs.getString("password"), rs.getString("phone"), rs.getString("department"),
                        rs.getString("year"), rs.getString("mode"), rs.getString("bio"),
                        rs.getString("role"), rs.getBoolean("is_blocked")));
            }
        }
        return list;
    }

    /** Loads listings, then attaches their images and buyer requests. */
    public synchronized List<Listing> loadListings() throws SQLException {
        List<Listing> list = new ArrayList<>();
        Map<String, Listing> byId = new HashMap<>();
        Map<String, List<String>> images = new HashMap<>();

        try (Connection con = connect(); Statement st = con.createStatement()) {
            try (ResultSet rs = st.executeQuery("SELECT * FROM listings ORDER BY created_at DESC")) {
                while (rs.next()) {
                    Listing l = new Listing(rs.getString("id"), rs.getString("owner_id"), rs.getString("title"),
                            rs.getString("category"), rs.getDouble("price"), rs.getString("item_condition"),
                            rs.getString("description"), rs.getString("location"), rs.getString("status"),
                            rs.getString("created_at"), rs.getString("image_url"));
                    list.add(l);
                    byId.put(l.getId(), l);
                }
            }
            try (ResultSet rs = st.executeQuery(
                    "SELECT listing_id, url FROM listing_images ORDER BY listing_id, position")) {
                while (rs.next()) {
                    String listingId = rs.getString("listing_id");
                    if (!images.containsKey(listingId)) {
                        images.put(listingId, new ArrayList<>());
                    }
                    images.get(listingId).add(rs.getString("url"));
                }
            }
            try (ResultSet rs = st.executeQuery("SELECT * FROM buyer_requests ORDER BY listing_id, position")) {
                while (rs.next()) {
                    Listing l = byId.get(rs.getString("listing_id"));
                    if (l != null) {
                        l.addRequestLast(new BuyerRequest(rs.getString("id"), rs.getString("buyer_id"),
                                rs.getString("message"), rs.getDouble("offer_price"),
                                rs.getString("status"), rs.getString("created_at")));
                    }
                }
            }
        }
        for (Map.Entry<String, List<String>> e : images.entrySet()) {
            Listing l = byId.get(e.getKey());
            if (l != null) {
                l.setImages(e.getValue());
            }
        }
        return list;
    }

    public synchronized List<Purchase> loadPurchases() throws SQLException {
        List<Purchase> list = new ArrayList<>();
        try (Connection con = connect();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM purchases ORDER BY purchased_at DESC")) {
            while (rs.next()) {
                list.add(new Purchase(rs.getString("id"), rs.getString("listing_id"), rs.getString("title"),
                        rs.getDouble("price"), rs.getString("seller_id"), rs.getString("buyer_id"),
                        rs.getString("purchased_at"), rs.getString("image_url")));
            }
        }
        return list;
    }

    // ------------------------------------------------------------------ save

    /** Insert a new user, or update it if the id already exists. */
    public synchronized void saveUser(User u) throws SQLException {
        // fields: id, name, email, password, phone, department, year, mode, bio, role, blocked
        String[] f = u.toFields();
        String sql = "INSERT INTO users (id, name, email, password, phone, department, year, mode, bio, role, is_blocked) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) AS n "
                + "ON DUPLICATE KEY UPDATE name = n.name, phone = n.phone, department = n.department, "
                + "year = n.year, mode = n.mode, bio = n.bio, is_blocked = n.is_blocked";
        try (Connection con = connect(); PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < 10; i++) {
                ps.setString(i + 1, f[i]);
            }
            ps.setBoolean(11, Boolean.parseBoolean(f[10]));
            ps.executeUpdate();
        }
    }

    /**
     * Insert or update a listing together with its images and buyer requests.
     * TRANSACTION: all three tables change together, or none of them do.
     */
    public synchronized void saveListing(Listing l) throws SQLException {
        // fields: id, ownerId, title, category, price, condition, description, location, status, createdAt, imageUrl
        String[] f = l.toFields();
        List<String> imageList = l.getImages();
        List<BuyerRequest> requests = l.getBuyerRequests();

        String upsert = "INSERT INTO listings (id, owner_id, title, category, price, item_condition, description, "
                + "location, status, created_at, image_url) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) AS n "
                + "ON DUPLICATE KEY UPDATE title = n.title, category = n.category, price = n.price, "
                + "item_condition = n.item_condition, description = n.description, location = n.location, "
                + "status = n.status, created_at = n.created_at, image_url = n.image_url";

        try (Connection con = connect()) {
            con.setAutoCommit(false);
            try {
                try (PreparedStatement ps = con.prepareStatement(upsert)) {
                    for (int i = 0; i < f.length; i++) {
                        ps.setString(i + 1, f[i]);
                    }
                    ps.setDouble(5, Double.parseDouble(f[4]));
                    ps.executeUpdate();
                }
                // Simplest way to keep the child rows in sync: delete them and insert the current ones.
                try (PreparedStatement del = con.prepareStatement("DELETE FROM listing_images WHERE listing_id = ?")) {
                    del.setString(1, l.getId());
                    del.executeUpdate();
                }
                try (PreparedStatement ins = con.prepareStatement(
                        "INSERT INTO listing_images (listing_id, position, url) VALUES (?, ?, ?)")) {
                    for (int i = 0; i < imageList.size(); i++) {
                        ins.setString(1, l.getId());
                        ins.setInt(2, i);
                        ins.setString(3, imageList.get(i));
                        ins.addBatch();
                    }
                    ins.executeBatch();
                }
                try (PreparedStatement del = con.prepareStatement("DELETE FROM buyer_requests WHERE listing_id = ?")) {
                    del.setString(1, l.getId());
                    del.executeUpdate();
                }
                try (PreparedStatement ins = con.prepareStatement(
                        "INSERT INTO buyer_requests (id, listing_id, buyer_id, message, offer_price, status, created_at, position) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                    for (int i = 0; i < requests.size(); i++) {
                        // fields: id, buyerId, message, offerPrice, status, createdAt
                        String[] r = requests.get(i).toFields();
                        ins.setString(1, r[0]);
                        ins.setString(2, l.getId());
                        ins.setString(3, r[1]);
                        ins.setString(4, r[2]);
                        ins.setDouble(5, Double.parseDouble(r[3]));
                        ins.setString(6, r[4]);
                        ins.setString(7, r[5]);
                        ins.setInt(8, i);
                        ins.addBatch();
                    }
                    ins.executeBatch();
                }
                con.commit();
            } catch (SQLException e) {
                con.rollback(); // undo everything from this method
                throw e;
            }
        }
    }

    /** Images and buyer requests are removed too (ON DELETE CASCADE). */
    public synchronized void deleteListing(String id) throws SQLException {
        try (Connection con = connect();
             PreparedStatement ps = con.prepareStatement("DELETE FROM listings WHERE id = ?")) {
            ps.setString(1, id);
            ps.executeUpdate();
        }
    }

    /** TRANSACTION: mark the listing Sold and record the purchase together. */
    public synchronized void savePurchase(Purchase p, String listingId) throws SQLException {
        // fields: id, listingId, title, price, sellerId, buyerId, purchasedAt, imageUrl
        String[] f = p.toFields();
        try (Connection con = connect()) {
            con.setAutoCommit(false);
            try (PreparedStatement upd = con.prepareStatement("UPDATE listings SET status = 'Sold' WHERE id = ?");
                 PreparedStatement ins = con.prepareStatement(
                         "INSERT INTO purchases (id, listing_id, title, price, seller_id, buyer_id, purchased_at, image_url) "
                                 + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                upd.setString(1, listingId);
                upd.executeUpdate();
                for (int i = 0; i < f.length; i++) {
                    ins.setString(i + 1, f[i]);
                }
                ins.setDouble(4, Double.parseDouble(f[3]));
                ins.executeUpdate();
                con.commit();
            } catch (SQLException e) {
                con.rollback();
                throw e;
            }
        }
    }
}
