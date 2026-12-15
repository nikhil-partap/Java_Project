package com.campusmarketplace.model;

import java.util.LinkedHashMap;
import java.util.Map;

/** An offer that a buyer sends on a listing. */
public class BuyerRequest extends BaseEntity {

    private final String buyerId;
    private final String message;
    private final double offerPrice;
    private final String status;
    private final String createdAt;

    public BuyerRequest(String id, String buyerId, String message, double offerPrice,
                        String status, String createdAt) {
        super(id);
        this.buyerId = buyerId;
        this.message = message;
        this.offerPrice = offerPrice;
        this.status = status;
        this.createdAt = createdAt;
    }

    public String getBuyerId() { return buyerId; }
    public String getMessage() { return message; }
    public double getOfferPrice() { return offerPrice; }
    public String getStatus() { return status; }
    public String getCreatedAt() { return createdAt; }

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", getId());
        map.put("buyerId", buyerId);
        map.put("message", message);
        map.put("offerPrice", offerPrice);
        map.put("status", status);
        map.put("createdAt", createdAt);
        return map;
    }
}
