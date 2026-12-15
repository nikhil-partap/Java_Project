package com.campusmarketplace.model;

import java.util.LinkedHashMap;
import java.util.Map;

/** The record of a completed sale. */
public class Purchase extends BaseEntity {

    private final String listingId;
    private final String title;
    private final double price;
    private final String sellerId;
    private final String buyerId;
    private final String purchasedAt;
    private final String imageUrl;

    public Purchase(String id, String listingId, String title, double price, String sellerId,
                    String buyerId, String purchasedAt, String imageUrl) {
        super(id);
        this.listingId = listingId;
        this.title = title;
        this.price = price;
        this.sellerId = sellerId;
        this.buyerId = buyerId;
        this.purchasedAt = purchasedAt;
        this.imageUrl = imageUrl;
    }

    public String getListingId() { return listingId; }
    public double getPrice() { return price; }

    /** Values for the purchases table, in the same order as its columns. */
    public Object[] toRow() {
        return new Object[] {getId(), listingId, title, price, sellerId, buyerId, purchasedAt, imageUrl};
    }

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", getId());
        map.put("listingId", listingId);
        map.put("title", title);
        map.put("price", price);
        map.put("sellerId", sellerId);
        map.put("buyerId", buyerId);
        map.put("purchasedAt", purchasedAt);
        map.put("imageUrl", imageUrl);
        return map;
    }
}
