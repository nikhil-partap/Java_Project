package com.campusmarketplace.model;

import java.time.Instant;
import java.util.Map;

/** Parent class of User, Listing, BuyerRequest and Purchase. */
public abstract class BaseEntity {

    private final String id;

    public BaseEntity(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    /** Every child class returns its own data here. It is sent to React as JSON. */
    public abstract Map<String, Object> toMap();

    /** Current time as text, like 2026-12-15T10:30:00Z. */
    public static String nowIso() {
        return Instant.now().toString();
    }
}
