-- ============================================================
--  POS SYSTEM — DATABASE SCHEMA
--  Stack: SQLite
--  Last updated: planning phase
-- ============================================================


-- ------------------------------------------------------------
-- SETTINGS
-- Global config for the shop
-- ------------------------------------------------------------
CREATE TABLE settings (
    id                          INTEGER PRIMARY KEY AUTOINCREMENT,
    shop_name                   TEXT NOT NULL,
    tax_percentage              REAL NOT NULL DEFAULT 0,
    low_stock_default_threshold INTEGER NOT NULL DEFAULT 10,
    receipt_footer              TEXT
);


-- ------------------------------------------------------------
-- USERS
-- Admin and cashier accounts
-- ------------------------------------------------------------
CREATE TABLE users (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    username     TEXT NOT NULL UNIQUE,
    password     TEXT NOT NULL,              -- store hashed, never plain text
    role         TEXT NOT NULL CHECK(role IN ('admin', 'cashier')),
    created_at   TEXT NOT NULL DEFAULT (datetime('now'))
);


-- ------------------------------------------------------------
-- CATEGORIES
-- Product categories
-- ------------------------------------------------------------
CREATE TABLE categories (
    id   INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL UNIQUE
);


-- ------------------------------------------------------------
-- SUPPLIERS
-- Who the pharmacy buys stock from
-- ------------------------------------------------------------
CREATE TABLE suppliers (
    id      INTEGER PRIMARY KEY AUTOINCREMENT,
    name    TEXT NOT NULL,
    phone   TEXT,
    address TEXT
);


-- ------------------------------------------------------------
-- PRODUCTS
-- The identity of each item sold
-- sell_price is the baseline default price
-- price_retail / price_wholesale are the tier baselines
-- stock is a running total (sum of all batch quantities remaining)
-- ------------------------------------------------------------
CREATE TABLE products (
    id                    INTEGER PRIMARY KEY AUTOINCREMENT,
    name                  TEXT NOT NULL,
    category_id           INTEGER REFERENCES categories(id),
    unit                  TEXT NOT NULL,         -- e.g. tablet, box, bottle
    sell_price            REAL NOT NULL,          -- default/fallback price
    price_retail          REAL NOT NULL,
    price_wholesale       REAL NOT NULL,
    stock                 INTEGER NOT NULL DEFAULT 0,
    low_stock_threshold   INTEGER NOT NULL DEFAULT 10,
    created_at            TEXT NOT NULL DEFAULT (datetime('now'))
);


-- ------------------------------------------------------------
-- PRODUCT BATCHES
-- Each restocking shipment creates a batch
-- Tracks buy price, expiry, and remaining quantity per batch
-- FIFO: oldest batch (earliest purchase_date) sold first
-- ------------------------------------------------------------
CREATE TABLE product_batches (
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    product_id         INTEGER NOT NULL REFERENCES products(id),
    supplier_id        INTEGER REFERENCES suppliers(id),
    quantity           INTEGER NOT NULL,          -- original quantity received
    quantity_remaining INTEGER NOT NULL,          -- decrements as stock is sold
    buy_price          REAL NOT NULL,
    purchase_date      TEXT NOT NULL,
    expiry_date        TEXT                        -- nullable, not all products expire
);


-- ------------------------------------------------------------
-- CUSTOMERS
-- Retail or wholesale buyers
-- price_tier determines baseline price used at sale time
-- ------------------------------------------------------------
CREATE TABLE customers (
    id                  INTEGER PRIMARY KEY AUTOINCREMENT,
    name                TEXT NOT NULL,
    phone               TEXT,
    address             TEXT,
    price_tier          TEXT NOT NULL DEFAULT 'retail'
                            CHECK(price_tier IN ('retail', 'wholesale', 'other')),
    discount_percentage REAL NOT NULL DEFAULT 0,
    created_at          TEXT NOT NULL DEFAULT (datetime('now'))
);


-- ------------------------------------------------------------
-- SALES
-- One record per transaction (the header)
-- payment_status: paid or unpaid (unpaid creates a debt record)
-- ------------------------------------------------------------
CREATE TABLE sales (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id        INTEGER NOT NULL REFERENCES users(id),
    customer_id    INTEGER REFERENCES customers(id),   -- nullable for walk-in
    subtotal       REAL NOT NULL,
    discount       REAL NOT NULL DEFAULT 0,
    tax            REAL NOT NULL DEFAULT 0,
    total          REAL NOT NULL,
    payment_status TEXT NOT NULL DEFAULT 'paid'
                       CHECK(payment_status IN ('paid', 'unpaid')),
    is_modified    INTEGER NOT NULL DEFAULT 0,         -- 1 if sale was adjusted later
    date           TEXT NOT NULL DEFAULT (datetime('now'))
);


-- ------------------------------------------------------------
-- SALE ITEMS
-- Individual line items within a sale
-- unit_price is the actual price charged (may differ from product baseline)
-- cashier can override price on the spot
-- ------------------------------------------------------------
CREATE TABLE sale_items (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    sale_id     INTEGER NOT NULL REFERENCES sales(id),
    product_id  INTEGER NOT NULL REFERENCES products(id),
    batch_id    INTEGER REFERENCES product_batches(id), -- which batch was deducted
    quantity    INTEGER NOT NULL,
    unit_price  REAL NOT NULL,                          -- actual price charged
    discount    REAL NOT NULL DEFAULT 0,
    subtotal    REAL NOT NULL
);


-- ------------------------------------------------------------
-- SALE ADJUSTMENTS
-- Tracks modifications made to a sale after the fact (returns/refunds)
-- ------------------------------------------------------------
CREATE TABLE sale_adjustments (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    sale_id     INTEGER NOT NULL REFERENCES sales(id),
    user_id     INTEGER NOT NULL REFERENCES users(id),
    reason      TEXT,
    adjusted_at TEXT NOT NULL DEFAULT (datetime('now'))
);


-- ------------------------------------------------------------
-- DEBTS
-- Created automatically when a sale is marked unpaid
-- ------------------------------------------------------------
CREATE TABLE debts (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    sale_id      INTEGER NOT NULL REFERENCES sales(id),
    customer_id  INTEGER NOT NULL REFERENCES customers(id),
    amount_owed  REAL NOT NULL,
    amount_paid  REAL NOT NULL DEFAULT 0,
    status       TEXT NOT NULL DEFAULT 'unpaid'
                     CHECK(status IN ('unpaid', 'partial', 'settled')),
    due_date     TEXT,
    created_at   TEXT NOT NULL DEFAULT (datetime('now'))
);


-- ------------------------------------------------------------
-- PURCHASES
-- Restocking orders from suppliers
-- Each purchase creates one or more product_batches
-- ------------------------------------------------------------
CREATE TABLE purchases (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    supplier_id INTEGER REFERENCES suppliers(id),
    user_id     INTEGER NOT NULL REFERENCES users(id),
    total       REAL NOT NULL,
    date        TEXT NOT NULL DEFAULT (datetime('now'))
);


-- ------------------------------------------------------------
-- PURCHASE ITEMS
-- Line items within a purchase order
-- Each purchase item maps to a product_batch created
-- ------------------------------------------------------------
CREATE TABLE purchase_items (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    purchase_id INTEGER NOT NULL REFERENCES purchases(id),
    product_id  INTEGER NOT NULL REFERENCES products(id),
    batch_id    INTEGER REFERENCES product_batches(id), -- the batch this created
    quantity    INTEGER NOT NULL,
    buy_price   REAL NOT NULL,
    expiry_date TEXT,
    subtotal    REAL NOT NULL
);


-- ------------------------------------------------------------
-- STOCK ADJUSTMENTS
-- Manual corrections to stock (damaged goods, counting errors, etc.)
-- Also triggered by returns
-- ------------------------------------------------------------
CREATE TABLE stock_adjustments (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    product_id      INTEGER NOT NULL REFERENCES products(id),
    batch_id        INTEGER REFERENCES product_batches(id),
    user_id         INTEGER NOT NULL REFERENCES users(id),
    quantity_change INTEGER NOT NULL,   -- positive = stock added, negative = stock removed
    reason          TEXT NOT NULL
                        CHECK(reason IN ('manual', 'damaged', 'return', 'correction')),
    note            TEXT,
    date            TEXT NOT NULL DEFAULT (datetime('now'))
);
