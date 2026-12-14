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

/**
 * Holds marketplace data in lists and enforces all business rules + MySQL persistence.
 */
public class MarketplaceService {

    private final List<User> users = Collections.synchronizedList(new ArrayList<>());
    private final List<Listing> listings = Collections.synchronizedList(new ArrayList<>());
    private final List<Purchase> purchases = Collections.synchronizedList(new ArrayList<>());

    private int userCounter = 0;
    private int listingCounter = 0;
    private int requestCounter = 0;
    private int purchaseCounter = 0;
    private int ordersProcessed = 0;

    private final MySqlStorage storage;

    public MarketplaceService(MySqlStorage storage) throws SQLException {
        this.storage = storage;

        if (storage.isEmpty()) {
            System.out.println("Database is empty, inserting demo data.");
            for (User u : SeedData.users()) storage.saveUser(u);
            for (Listing l : SeedData.listings()) storage.saveListing(l);
        }

        users.addAll(storage.loadUsers());
        listings.addAll(storage.loadListings());
        purchases.addAll(storage.loadPurchases());

        System.out.printf("Loaded %d users, %d listings, %d purchases from MySQL%n",
                users.size(), listings.size(), purchases.size());
    }

    // ---- State ----

    public Map<String, Object> getState() {
        Map<String, Object> state = new LinkedHashMap<>();
        synchronized (users) { state.put("users", new ArrayList<>(users)); }
        synchronized (listings) { state.put("listings", new ArrayList<>(listings)); }
        synchronized (purchases) { state.put("purchaseHistory", new ArrayList<>(purchases)); }
        return state;
    }

    // ---- Auth & Users ----

    public User login(Map<String, Object> body) throws ApiException {
        String email = text(body, "email").trim();
        String password = text(body, "password");
        synchronized (users) {
            for (User u : users) {
                if (u.getEmail().equalsIgnoreCase(email) && u.checkPassword(password)) {
                    if (u.isBlocked()) {
                        throw new ApiException(403, "This account has been suspended by an administrator.");
                    }
                    return u;
                }
            }
        }
        throw new ApiException(401, "Invalid email or password.");
    }

    public synchronized User register(Map<String, Object> body) throws ApiException {
        String email = text(body, "email").trim().toLowerCase();
        String password = text(body, "password");
        if (email.isEmpty() || password.isEmpty()) {
            throw new ApiException(400, "Email and password are required.");
        }
        for (User u : users) {
            if (u.getEmail().equalsIgnoreCase(email)) {
                throw new ApiException(409, "An account with this email already exists.");
            }
        }
        String name = text(body, "name").trim();
        if (name.isEmpty()) {
            int at = email.indexOf('@');
            name = at > 0 ? email.substring(0, at) : email;
        }
        String id = nextId("u-", ++userCounter);
        User user = new User(id, name, email, password, text(body, "phone"),
                text(body, "department"), text(body, "year"), "buyer", text(body, "bio"), "user", false);
        users.add(user);
        saveUserQuietly(user);
        return user;
    }

    public User updateUser(String id, Map<String, Object> patch) throws ApiException {
        User user = findUser(id);
        if (patch.containsKey("mode")) {
            String mode = text(patch, "mode").trim().toLowerCase();
            if (!mode.equals("buyer") && !mode.equals("seller")) {
                throw new ApiException(400, "mode must be 'buyer' or 'seller'.");
            }
            user.setMode(mode);
        }
        if (patch.containsKey("name") && !text(patch, "name").isBlank()) {
            user.setName(text(patch, "name").trim());
        }
        if (patch.containsKey("phone")) user.setPhone(text(patch, "phone"));
        if (patch.containsKey("department")) user.setDepartment(text(patch, "department"));
        if (patch.containsKey("year")) user.setYear(text(patch, "year"));
        if (patch.containsKey("bio")) user.setBio(text(patch, "bio"));
        saveUserQuietly(user);
        return user;
    }

    public User toggleBlock(String id) throws ApiException {
        User user = findUser(id);
        user.toggleBlocked();
        saveUserQuietly(user);
        return user;
    }

    // ---- Listings ----

    public List<Listing> getListings(String category, String search, String sort) {
        String cat = category == null ? "" : category.trim();
        String term = search == null ? "" : search.trim().toLowerCase();

        List<Listing> result = new ArrayList<>();
        synchronized (listings) {
            for (Listing l : listings) {
                boolean catOk = cat.isEmpty() || cat.equalsIgnoreCase("all")
                        || cat.equalsIgnoreCase(l.getCategory());
                boolean searchOk = term.isEmpty()
                        || lower(l.getTitle()).contains(term)
                        || lower(l.getDescription()).contains(term);
                if (catOk && searchOk) {
                    result.add(l);
                }
            }
        }

        String s = sort == null ? "" : sort.trim().toLowerCase();
        if (s.equals("price_asc")) {
            result.sort(Comparator.comparingDouble(Listing::getPrice));
        } else if (s.equals("price_desc")) {
            result.sort(Comparator.comparingDouble(Listing::getPrice).reversed());
        } else if (s.equals("newest")) {
            Collections.sort(result);
        }
        return result;
    }

    public synchronized Listing createListing(Map<String, Object> body) throws ApiException {
        User owner = findUserOrNull(text(body, "ownerId").trim());
        if (owner == null) {
            throw new ApiException(400, "ownerId does not match any user.");
        }
        if (owner.isBlocked()) {
            throw new ApiException(403, "Blocked users cannot create listings.");
        }
        String title = text(body, "title").trim();
        if (title.isEmpty()) {
            throw new ApiException(400, "Title is required.");
        }
        if (body.get("price") == null) {
            throw new ApiException(400, "Price is required.");
        }
        double price = checkPrice(number(body, "price"));

        String id = text(body, "id").trim();
        if (id.isEmpty() || findListingOrNull(id) != null) {
            id = nextId("l-", ++listingCounter);
        }
        String status = body.get("status") == null ? "Available" : normalizeStatus(text(body, "status"));
        String createdAt = text(body, "createdAt").isBlank() ? BaseEntity.nowIso() : text(body, "createdAt");

        Listing listing = new Listing(id, owner.getId(), title, text(body, "category"), price,
                text(body, "condition"), text(body, "description"), text(body, "location"),
                status, createdAt, text(body, "imageUrl"));
        applyImages(listing, body);
        if (body.get("buyerRequests") != null) {
            listing.setBuyerRequests(parseRequests(body.get("buyerRequests"), price));
        }
        listings.add(0, listing);
        saveListingQuietly(listing);
        return listing;
    }

    public Listing updateListing(String id, Map<String, Object> patch) throws ApiException {
        Listing listing = findListing(id);
        synchronized (listing) {
            if (patch.containsKey("title")) {
                String title = text(patch, "title").trim();
                if (title.isEmpty()) throw new ApiException(400, "Title is required.");
                listing.setTitle(title);
            }
            if (patch.containsKey("price")) listing.setPrice(checkPrice(number(patch, "price")));
            if (patch.containsKey("status")) listing.setStatus(normalizeStatus(text(patch, "status")));
            if (patch.containsKey("category")) listing.setCategory(text(patch, "category"));
            if (patch.containsKey("condition")) listing.setCondition(text(patch, "condition"));
            if (patch.containsKey("description")) listing.setDescription(text(patch, "description"));
            if (patch.containsKey("location")) listing.setLocation(text(patch, "location"));
            if (patch.containsKey("createdAt")) listing.setCreatedAt(text(patch, "createdAt"));
            if (patch.containsKey("imageUrl") || patch.containsKey("images")) {
                if (patch.containsKey("imageUrl")) listing.setImageUrl(text(patch, "imageUrl"));
                applyImages(listing, patch);
            }
            if (patch.get("buyerRequests") != null) {
                listing.setBuyerRequests(parseRequests(patch.get("buyerRequests"), listing.getPrice()));
            }
        }
        saveListingQuietly(listing);
        return listing;
    }

    public void deleteListing(String id) throws ApiException {
        Listing listing = findListing(id);
        listings.remove(listing);
        try {
            storage.deleteListing(id);
        } catch (SQLException e) {
            System.out.println("WARNING: could not delete listing " + id + ": " + e.getMessage());
        }
    }

    public Listing addRequest(String listingId, Map<String, Object> body) throws ApiException {
        Listing listing = findListing(listingId);
        String buyerId = text(body, "buyerId").trim();
        User buyer = findUserOrNull(buyerId);
        if (buyer == null) throw new ApiException(400, "buyerId does not match any user.");
        if (buyer.isBlocked()) throw new ApiException(403, "This account has been suspended by an administrator.");

        double offer = body.get("offerPrice") == null ? listing.getPrice() : checkPrice(number(body, "offerPrice"));
        BuyerRequest request = parseRequest(body, offer);

        synchronized (listing) {
            if ("Sold".equals(listing.getStatus())) {
                throw new ApiException(409, "This item has already been sold.");
            }
            listing.addRequestFirst(request);
            if ("Available".equals(listing.getStatus())) {
                listing.setStatus("Pending");
            }
        }
        saveListingQuietly(listing);
        return listing;
    }

    // ---- Purchases ----

    public Purchase purchase(String listingId, Map<String, Object> body) throws ApiException {
        Listing listing = findListing(listingId);
        String buyerId = text(body, "buyerId").trim();
        User buyer = findUserOrNull(buyerId);
        if (buyer != null && buyer.isBlocked()) {
            throw new ApiException(403, "This account has been suspended by an administrator.");
        }

        Purchase purchase;
        // Lock this single listing so two simultaneous buyers cannot both buy it
        synchronized (listing) {
            if ("Sold".equals(listing.getStatus())) {
                throw new ApiException(409, "This item has already been sold.");
            }
            if (buyerId.isEmpty()) {
                List<BuyerRequest> requests = listing.getBuyerRequests();
                buyerId = requests.isEmpty() ? "unknown" : requests.get(0).getBuyerId();
            }
            listing.setStatus("Sold");
            String pid = nextId("p-", ++purchaseCounter);
            purchase = new Purchase(pid, listing.getId(), listing.getTitle(), listing.getPrice(),
                    listing.getOwnerId(), buyerId, BaseEntity.nowIso(), listing.getImageUrl());
            purchases.add(0, purchase);
            ordersProcessed++;
        }

        try {
            storage.savePurchase(purchase, listing.getId());
        } catch (SQLException e) {
            System.out.println("WARNING: could not save purchase " + purchase.getId() + ": " + e.getMessage());
        }
        return purchase;
    }

    public List<Purchase> getPurchases() {
        synchronized (purchases) {
            return new ArrayList<>(purchases);
        }
    }

    // ---- Stats (used by MarketplaceMonitorThread) ----

    public Map<String, Object> computeStats() {
        int available = 0, pending = 0, sold = 0;
        Map<String, Integer> byCategory = new TreeMap<>();
        List<Listing> snapshot;
        synchronized (listings) { snapshot = new ArrayList<>(listings); }

        for (Listing l : snapshot) {
            String status = l.getStatus();
            if ("Available".equals(status)) available++;
            else if ("Pending".equals(status)) pending++;
            else if ("Sold".equals(status)) sold++;

            String cat = (l.getCategory() == null || l.getCategory().isBlank()) ? "Other" : l.getCategory();
            byCategory.put(cat, byCategory.getOrDefault(cat, 0) + 1);
        }

        double revenue = 0;
        synchronized (purchases) {
            for (Purchase p : purchases) revenue += p.getPrice();
        }

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalListings", snapshot.size());
        stats.put("available", available);
        stats.put("pending", pending);
        stats.put("sold", sold);
        stats.put("totalUsers", users.size());
        stats.put("ordersProcessed", ordersProcessed);
        stats.put("revenue", revenue);
        stats.put("byCategory", byCategory);
        stats.put("lastUpdated", BaseEntity.nowIso());
        return stats;
    }

    // ---- Helpers ----

    private User findUser(String id) throws ApiException {
        User u = findUserOrNull(id);
        if (u == null) throw new ApiException(404, "User not found: " + id);
        return u;
    }

    private User findUserOrNull(String id) {
        synchronized (users) {
            for (User u : users) {
                if (u.getId().equals(id)) return u;
            }
        }
        return null;
    }

    private Listing findListing(String id) throws ApiException {
        Listing l = findListingOrNull(id);
        if (l == null) throw new ApiException(404, "Listing not found: " + id);
        return l;
    }

    private Listing findListingOrNull(String id) {
        synchronized (listings) {
            for (Listing l : listings) {
                if (l.getId().equals(id)) return l;
            }
        }
        return null;
    }

    private String nextId(String prefix, int start) {
        int n = start;
        String id = prefix + n;
        while (findUserOrNull(id) != null || findListingOrNull(id) != null || findPurchaseOrNull(id) != null) {
            id = prefix + (++n);
        }
        return id;
    }

    private Purchase findPurchaseOrNull(String id) {
        synchronized (purchases) {
            for (Purchase p : purchases) {
                if (p.getId().equals(id)) return p;
            }
        }
        return null;
    }

    private void saveUserQuietly(User user) {
        try {
            storage.saveUser(user);
        } catch (SQLException e) {
            System.out.println("WARNING: could not save user " + user.getId() + ": " + e.getMessage());
        }
    }

    private void saveListingQuietly(Listing listing) {
        try {
            storage.saveListing(listing);
        } catch (SQLException e) {
            System.out.println("WARNING: could not save listing " + listing.getId() + ": " + e.getMessage());
        }
    }

    private static String normalizeStatus(String status) throws ApiException {
        for (String allowed : new String[] {"Available", "Pending", "Sold"}) {
            if (allowed.equalsIgnoreCase(status.trim())) return allowed;
        }
        throw new ApiException(400, "status must be Available, Pending or Sold.");
    }

    private static double checkPrice(double price) throws ApiException {
        if (Double.isNaN(price) || price < 0) {
            throw new ApiException(400, "Price must be a number >= 0.");
        }
        return price;
    }

    private static void applyImages(Listing listing, Map<String, Object> body) {
        List<String> images = new ArrayList<>();
        if (body.get("images") instanceof List<?>) {
            for (Object o : (List<?>) body.get("images")) {
                if (o != null && !o.toString().isBlank()) images.add(o.toString());
            }
        }
        String imageUrl = listing.getImageUrl() == null ? "" : listing.getImageUrl();
        if (images.isEmpty() && !imageUrl.isBlank()) images.add(imageUrl);
        if (imageUrl.isBlank() && !images.isEmpty()) listing.setImageUrl(images.get(0));
        listing.setImages(images);
    }

    private List<BuyerRequest> parseRequests(Object raw, double defaultOffer) throws ApiException {
        List<BuyerRequest> list = new ArrayList<>();
        if (raw instanceof List<?>) {
            for (Object item : (List<?>) raw) {
                if (item instanceof Map<?, ?>) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> map = (Map<String, Object>) item;
                    double offer = map.get("offerPrice") == null ? defaultOffer : number(map, "offerPrice");
                    list.add(parseRequest(map, offer));
                }
            }
        }
        return list;
    }

    private BuyerRequest parseRequest(Map<String, Object> map, double offer) {
        String id = text(map, "id").trim();
        if (id.isEmpty()) id = "r-" + System.currentTimeMillis() + "-" + (++requestCounter);
        String status = text(map, "status").isBlank() ? "Pending" : text(map, "status");
        String createdAt = text(map, "createdAt").isBlank() ? BaseEntity.nowIso() : text(map, "createdAt");
        return new BuyerRequest(id, text(map, "buyerId").trim(), text(map, "message"), offer, status, createdAt);
    }

    private static String text(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? "" : value.toString();
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase();
    }

    private static double number(Map<String, Object> map, String key) throws ApiException {
        Object value = map.get(key);
        if (value instanceof Number) return ((Number) value).doubleValue();
        try {
            return Double.parseDouble(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            throw new ApiException(400, "'" + key + "' must be a number.");
        }
    }
}
