-- Campus Marketplace database
-- Run once as the MySQL root user:
--   mysql -u root -p < schema.sql
-- It creates the database, an app user for the Java backend, and the tables.
-- The demo data is inserted by the Java backend the first time it starts.

CREATE DATABASE IF NOT EXISTS campus_marketplace;

-- Local-only user for the backend (same values as db.properties)
CREATE USER IF NOT EXISTS 'campus_app'@'localhost' IDENTIFIED BY 'CampusApp#2026';
GRANT SELECT, INSERT, UPDATE, DELETE ON campus_marketplace.* TO 'campus_app'@'localhost';

USE campus_marketplace;

CREATE TABLE IF NOT EXISTS users (
    id          VARCHAR(40)  PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    email       VARCHAR(150) NOT NULL UNIQUE,
    password    VARCHAR(100) NOT NULL,
    phone       VARCHAR(30),
    department  VARCHAR(100),
    year        VARCHAR(20),
    mode        VARCHAR(10)  NOT NULL DEFAULT 'buyer',   -- buyer / seller
    bio         TEXT,
    role        VARCHAR(10)  NOT NULL DEFAULT 'user',    -- user / admin
    is_blocked  BOOLEAN      NOT NULL DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS listings (
    id             VARCHAR(40)   PRIMARY KEY,
    owner_id       VARCHAR(40)   NOT NULL,
    title          VARCHAR(150)  NOT NULL,
    category       VARCHAR(50),
    price          DECIMAL(10,2) NOT NULL CHECK (price >= 0),
    item_condition VARCHAR(30),
    description    TEXT,
    location       VARCHAR(100),
    status         VARCHAR(10)   NOT NULL DEFAULT 'Available',  -- Available / Pending / Sold
    created_at     VARCHAR(30),
    image_url      LONGTEXT,
    FOREIGN KEY (owner_id) REFERENCES users(id)
);

-- One listing can have many images (1-to-many)
CREATE TABLE IF NOT EXISTS listing_images (
    listing_id  VARCHAR(40) NOT NULL,
    position    INT         NOT NULL,
    url         LONGTEXT    NOT NULL,
    PRIMARY KEY (listing_id, position),
    FOREIGN KEY (listing_id) REFERENCES listings(id) ON DELETE CASCADE
);

-- Offers that buyers send on a listing
CREATE TABLE IF NOT EXISTS buyer_requests (
    id           VARCHAR(40)   PRIMARY KEY,
    listing_id   VARCHAR(40)   NOT NULL,
    buyer_id     VARCHAR(40)   NOT NULL,
    message      TEXT,
    offer_price  DECIMAL(10,2) NOT NULL,
    status       VARCHAR(10)   NOT NULL DEFAULT 'Pending',
    created_at   VARCHAR(30),
    position     INT           NOT NULL,   -- keeps the newest-first order
    FOREIGN KEY (listing_id) REFERENCES listings(id) ON DELETE CASCADE,
    FOREIGN KEY (buyer_id)   REFERENCES users(id)
);

-- Completed orders. No foreign key on listing_id so the record stays if the listing is deleted.
CREATE TABLE IF NOT EXISTS purchases (
    id            VARCHAR(40)   PRIMARY KEY,
    listing_id    VARCHAR(40)   NOT NULL,
    title         VARCHAR(150)  NOT NULL,
    price         DECIMAL(10,2) NOT NULL,
    seller_id     VARCHAR(40)   NOT NULL,
    buyer_id      VARCHAR(40)   NOT NULL,
    purchased_at  VARCHAR(30)   NOT NULL,
    image_url     LONGTEXT
);
