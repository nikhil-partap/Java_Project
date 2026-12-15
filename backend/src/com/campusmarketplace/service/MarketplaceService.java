package com.campusmarketplace.service;

import com.campusmarketplace.exception.ApiException;
import com.campusmarketplace.model.BaseEntity;
import com.campusmarketplace.model.BuyerRequest;
import com.campusmarketplace.model.Listing;
import com.campusmarketplace.model.Purchase;
import com.campusmarketplace.model.User;
import com.campusmarketplace.storage.MySqlStorage;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * All the rules of the marketplace.
 * Data is read from MySQL once at startup and kept in these lists. Every change is also saved to MySQL.
 * The public methods are synchronized, so only one thread can use the lists at a time.
 */
public class MarketplaceService {

    private final MySqlStorage storage;
    private final List<User> users;
    private final List<Listing> listings;
    private final List<Purchase> purchases;

    public MarketplaceService(MySqlStorage storage) throws SQLException {
        this.storage = storage;

        if (storage.isEmpty()) {
            System.out.println("Database is empty, inserting demo data.");
            for (User user : SeedData.users()) storage.saveUser(user);
            for (Listing listing : SeedData.listings()) storage.saveListing(listing);
        }

        users = storage.loadUsers();
        listings = storage.loadListings();
        purchases = storage.loadPurchases();
        System.out.println("Loaded " + users.size() + " users, " + listings.size() + " listings, "
                + purchases.size() + " purchases from MySQL");
    }

    /** Everything React needs when the page opens. */
    public synchronized Map<String, Object> getState() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("users", new ArrayList<>(users));
        state.put("listings", new ArrayList<>(listings));
        state.put("purchaseHistory", new ArrayList<>(purchases));
        return state;
    }

    // ---- Users ----

    public synchronized User login(Map<String, Object> body) throws ApiException {
        String email = text(body, "email");
        String password = text(body, "password");
        for (User user : users) {
            if (user.getEmail().equalsIgnoreCase(email) && user.checkPassword(password)) {
                checkNotBlocked(user);
                return user;
            }
        }
        throw new ApiException(401, "Invalid email or password.");
    }

    public synchronized User register(Map<String, Object> body) throws ApiException, SQLException {
        String name = text(body, "name");
        String email = text(body, "email").toLowerCase();
        String password = text(body, "password");
        if (email.isEmpty() || password.isEmpty()) {
            throw new ApiException(400, "Email and password are required.");
        }
        for (User user : users) {
            if (user.getEmail().equalsIgnoreCase(email)) {
                throw new ApiException(409, "An account with this email already exists.");
            }
        }
        if (name.isEmpty()) {
            name = email.split("@")[0];
        }

        User user = new User(newId("u-"), name, email, password, text(body, "phone"),
                text(body, "department"), text(body, "year"), "buyer", text(body, "bio"), "user", false);
        storage.saveUser(user);
        users.add(user);
        return user;
    }

    public synchronized User updateUser(String id, Map<String, Object> body) throws ApiException, SQLException {
        User user = findUser(id);
        if (body.containsKey("mode")) {
            String mode = text(body, "mode");
            if (!mode.equals("buyer") && !mode.equals("seller")) {
                throw new ApiException(400, "mode must be 'buyer' or 'seller'.");
            }
            user.setMode(mode);
        }
        if (!text(body, "name").isEmpty()) user.setName(text(body, "name"));
        if (body.containsKey("phone")) user.setPhone(text(body, "phone"));
        if (body.containsKey("department")) user.setDepartment(text(body, "department"));
        if (body.containsKey("year")) user.setYear(text(body, "year"));
        if (body.containsKey("bio")) user.setBio(text(body, "bio"));
        storage.saveUser(user);
        return user;
    }

    public synchronized User toggleBlock(String id) throws ApiException, SQLException {
        User user = findUser(id);
        user.toggleBlocked();
        storage.saveUser(user);
        return user;
    }

    // ---- Listings ----

    public synchronized List<Listing> getListings(String category, String search, String sort) {
        List<Listing> result = new ArrayList<>();
        for (Listing listing : listings) {
            boolean categoryOk = category.isEmpty() || category.equalsIgnoreCase("all")
                    || category.equalsIgnoreCase(listing.getCategory());
            String words = (listing.getTitle() + " " + listing.getDescription()).toLowerCase();
            if (categoryOk && words.contains(search.toLowerCase())) {
                result.add(listing);
            }
        }

        if (sort.equals("price_asc")) {
            result.sort(Comparator.comparingDouble(Listing::getPrice));
        } else if (sort.equals("price_desc")) {
            result.sort(Comparator.comparingDouble(Listing::getPrice).reversed());
        } else if (sort.equals("newest")) {
            Collections.sort(result); // uses compareTo() in Listing
        }
        return result;
    }

    public synchronized Listing createListing(Map<String, Object> body) throws ApiException, SQLException {
        User owner = findUser(text(body, "ownerId"));
        checkNotBlocked(owner);

        Listing listing = new Listing(newId("l-"), owner.getId(), title(body), text(body, "category"),
                price(body, "price"), text(body, "condition"), text(body, "description"),
                text(body, "location"), "Available", BaseEntity.nowIso(), text(body, "imageUrl"));
        listing.setImages(images(body));
        storage.saveListing(listing);
        listings.add(0, listing); // newest first
        return listing;
    }

    public synchronized Listing updateListing(String id, Map<String, Object> body) throws ApiException, SQLException {
        Listing listing = findListing(id);
        if (body.containsKey("title")) listing.setTitle(title(body));
        if (body.containsKey("price")) listing.setPrice(price(body, "price"));
        if (body.containsKey("category")) listing.setCategory(text(body, "category"));
        if (body.containsKey("condition")) listing.setCondition(text(body, "condition"));
        if (body.containsKey("description")) listing.setDescription(text(body, "description"));
        if (body.containsKey("location")) listing.setLocation(text(body, "location"));
        if (body.containsKey("imageUrl")) {
            listing.setImageUrl(text(body, "imageUrl"));
            listing.setImages(images(body));
        }
        storage.saveListing(listing);
        return listing;
    }

    public synchronized void deleteListing(String id) throws ApiException, SQLException {
        Listing listing = findListing(id);
        storage.deleteListing(id);
        listings.remove(listing);
    }

    /** A buyer sends an offer. The listing changes from Available to Pending. */
    public synchronized Listing addRequest(String listingId, Map<String, Object> body) throws ApiException, SQLException {
        Listing listing = findListing(listingId);
        User buyer = findUser(text(body, "buyerId"));
        checkNotBlocked(buyer);
        checkNotSold(listing);

        BuyerRequest request = new BuyerRequest(newId("r-"), buyer.getId(), text(body, "message"),
                price(body, "offerPrice"), "Pending", BaseEntity.nowIso());
        List<BuyerRequest> requests = new ArrayList<>(listing.getBuyerRequests());
        requests.add(0, request); // newest first
        listing.setBuyerRequests(requests);
        listing.setStatus("Pending");
        storage.saveListing(listing);
        return listing;
    }

    // ---- Purchases ----

    /**
     * Sells a listing. Because of synchronized, if two buyers come at the same time the second one
     * waits, then sees "Sold" and gets a 409 error. So one item can never be sold twice.
     */
    public synchronized Purchase purchase(String listingId, Map<String, Object> body) throws ApiException, SQLException {
        Listing listing = findListing(listingId);
        String buyerId = text(body, "buyerId"); // "unknown" if nobody sent a request
        checkNotSold(listing);
        for (User user : users) {
            if (user.getId().equals(buyerId)) checkNotBlocked(user);
        }

        Purchase purchase = new Purchase(newId("p-"), listing.getId(), listing.getTitle(), listing.getPrice(),
                listing.getOwnerId(), buyerId, BaseEntity.nowIso(), listing.getImageUrl());
        storage.savePurchase(purchase);
        listing.setStatus("Sold");
        purchases.add(0, purchase);
        return purchase;
    }

    public synchronized List<Purchase> getPurchases() {
        return new ArrayList<>(purchases);
    }

    /** Numbers for the admin page. MarketplaceMonitorThread calls this every 3 seconds. */
    public synchronized Map<String, Object> computeStats() {
        int available = 0;
        int pending = 0;
        int sold = 0;
        Map<String, Integer> byCategory = new TreeMap<>(); // TreeMap keeps the categories in A-Z order
        for (Listing listing : listings) {
            if (listing.getStatus().equals("Available")) available++;
            else if (listing.getStatus().equals("Pending")) pending++;
            else sold++;

            String category = listing.getCategory();
            byCategory.put(category, byCategory.getOrDefault(category, 0) + 1);
        }

        double revenue = 0;
        for (Purchase purchase : purchases) {
            revenue += purchase.getPrice();
        }

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalListings", listings.size());
        stats.put("available", available);
        stats.put("pending", pending);
        stats.put("sold", sold);
        stats.put("totalUsers", users.size());
        stats.put("ordersProcessed", purchases.size());
        stats.put("revenue", revenue);
        stats.put("byCategory", byCategory);
        stats.put("lastUpdated", BaseEntity.nowIso());
        return stats;
    }

    // ---- Small helper methods ----

    private User findUser(String id) throws ApiException {
        for (User user : users) {
            if (user.getId().equals(id)) return user;
        }
        throw new ApiException(404, "User not found: " + id);
    }

    private Listing findListing(String id) throws ApiException {
        for (Listing listing : listings) {
            if (listing.getId().equals(id)) return listing;
        }
        throw new ApiException(404, "Listing not found: " + id);
    }

    private void checkNotBlocked(User user) throws ApiException {
        if (user.isBlocked()) {
            throw new ApiException(403, "This account has been suspended by an administrator.");
        }
    }

    private void checkNotSold(Listing listing) throws ApiException {
        if (listing.getStatus().equals("Sold")) {
            throw new ApiException(409, "This item has already been sold.");
        }
    }

    /** A random id that never repeats, like u-3f2a... */
    private String newId(String prefix) {
        return prefix + UUID.randomUUID();
    }

    /** Reads one value from the request as text. A missing value becomes "". */
    private String text(Map<String, Object> body, String key) {
        Object value = body.get(key);
        return value == null ? "" : value.toString().trim();
    }

    private String title(Map<String, Object> body) throws ApiException {
        String title = text(body, "title");
        if (title.isEmpty()) {
            throw new ApiException(400, "Title is required.");
        }
        return title;
    }

    private double price(Map<String, Object> body, String key) throws ApiException {
        try {
            double price = Double.parseDouble(text(body, key));
            if (price >= 0) return price;
        } catch (NumberFormatException e) {
            // not a number: the error below is sent
        }
        throw new ApiException(400, "Price must be a number, 0 or more.");
    }

    /** The photos of a listing. Each one is a link or base64 text. */
    private List<String> images(Map<String, Object> body) {
        List<String> images = new ArrayList<>();
        if (body.get("images") instanceof List<?>) {
            for (Object image : (List<?>) body.get("images")) {
                images.add(String.valueOf(image));
            }
        }
        if (images.isEmpty()) {
            images.add(text(body, "imageUrl"));
        }
        return images;
    }
}
