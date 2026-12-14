package com.campusmarketplace.model;

import java.time.Instant;
import java.util.Map;

/**
 * Base class for User, Listing, BuyerRequest, and Purchase.
 */
public abstract class BaseEntity {

    private final String id;

    protected BaseEntity(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    public abstract Map<String, Object> toMap();

    public abstract String[] toFields();

    /** Current UTC timestamp matching JavaScript's new Date().toISOString(). */
    public static String nowIso() {
        return Instant.now().toString();
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + "[id=" + id + "]";
    }
}
