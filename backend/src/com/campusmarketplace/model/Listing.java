package com.campusmarketplace.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** An item for sale. Comparable gives it a default sort order: newest first. */
public class Listing extends BaseEntity implements Comparable<Listing> {

    private final String ownerId;
    private String title;
    private String category;
    private double price;
    private String condition;
    private String description;
    private String location;
    private String status; // "Available", "Pending" or "Sold"
    private final String createdAt;
    private String imageUrl;
    private List<String> images = new ArrayList<>();
    private List<BuyerRequest> buyerRequests = new ArrayList<>();

    public Listing(String id, String ownerId, String title, String category, double price,
                   String condition, String description, String location, String status,
                   String createdAt, String imageUrl) {
        super(id);
        this.ownerId = ownerId;
        this.title = title;
        this.category = category;
        this.price = price;
        this.condition = condition;
        this.description = description;
        this.location = location;
        this.status = status;
        this.createdAt = createdAt;
        this.imageUrl = imageUrl;
    }

    public String getOwnerId() { return ownerId; }
    public String getTitle() { return title; }
    public String getCategory() { return category; }
    public double getPrice() { return price; }
    public String getDescription() { return description; }
    public String getStatus() { return status; }
    public String getImageUrl() { return imageUrl; }
    public List<String> getImages() { return images; }
    public List<BuyerRequest> getBuyerRequests() { return buyerRequests; }

    public void setTitle(String title) { this.title = title; }
    public void setCategory(String category) { this.category = category; }
    public void setPrice(double price) { this.price = price; }
    public void setCondition(String condition) { this.condition = condition; }
    public void setDescription(String description) { this.description = description; }
    public void setLocation(String location) { this.location = location; }
    public void setStatus(String status) { this.status = status; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public void setImages(List<String> images) { this.images = images; }
    public void setBuyerRequests(List<BuyerRequest> buyerRequests) { this.buyerRequests = buyerRequests; }

    /** Used by Collections.sort(): the newest listing comes first. */
    @Override
    public int compareTo(Listing other) {
        return other.createdAt.compareTo(this.createdAt);
    }

    /** Values for the listings table, in the same order as its columns. */
    public Object[] toRow() {
        return new Object[] {getId(), ownerId, title, category, price, condition, description,
                location, status, createdAt, imageUrl};
    }

    @Override
    public Map<String, Object> toMap() {
        List<Object> requests = new ArrayList<>();
        for (BuyerRequest r : buyerRequests) {
            requests.add(r.toMap());
        }

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", getId());
        map.put("ownerId", ownerId);
        map.put("title", title);
        map.put("category", category);
        map.put("price", price);
        map.put("condition", condition);
        map.put("description", description);
        map.put("location", location);
        map.put("status", status);
        map.put("createdAt", createdAt);
        map.put("imageUrl", imageUrl);
        map.put("images", images);
        map.put("buyerRequests", requests);
        return map;
    }
}
