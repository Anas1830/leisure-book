-- V2: orders
-- Creates 3 tables: orders, order_items, order_status_history

-- ============================================================
-- 1. ORDERS
-- ============================================================
CREATE TABLE orders (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    reference   VARCHAR(12)   NOT NULL,                            -- random code used in URLs
    user_id     BIGINT        NOT NULL,
    status      VARCHAR(20)   NOT NULL DEFAULT 'PENDING_PAYMENT',
    total       NUMERIC(10,2) NOT NULL,
    expires_at  TIMESTAMPTZ   NOT NULL,                            -- pay before this time
    version     INT           NOT NULL DEFAULT 0,                  -- optimistic locking (Step 3)
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT orders_user_fk       FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT orders_reference_uq  UNIQUE (reference),
    CONSTRAINT orders_status_ck     CHECK (status IN ('PENDING_PAYMENT', 'PAYMENT_PROCESSING',
                                                      'PAID', 'EXPIRED', 'CANCELLED')),
    CONSTRAINT orders_total_ck      CHECK (total >= 0)
);

-- "My orders", newest first (A07)
CREATE INDEX orders_user_idx ON orders (user_id, created_at DESC);

-- Expiry job: find unpaid orders whose time is over (Step 3)
CREATE INDEX orders_status_expires_idx ON orders (status, expires_at);


-- ============================================================
-- 2. ORDER_ITEMS  (middle table: orders <-> slots)
-- ============================================================
CREATE TABLE order_items (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id    BIGINT        NOT NULL,
    slot_id     BIGINT        NOT NULL,
    quantity    INT           NOT NULL,   -- spots held on this slot
    unit_price  NUMERIC(10,2) NOT NULL,   -- price copied at booking time
    line_total  NUMERIC(10,2) NOT NULL,   -- unit_price x quantity

    CONSTRAINT order_items_order_fk       FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT order_items_slot_fk        FOREIGN KEY (slot_id)  REFERENCES slots (id),
    CONSTRAINT order_items_order_slot_uq  UNIQUE (order_id, slot_id),   -- also the index for order_id
    CONSTRAINT order_items_quantity_ck    CHECK (quantity > 0),
    CONSTRAINT order_items_price_ck       CHECK (unit_price >= 0 AND line_total >= 0)
);

-- Find the items of one slot (for example, when spots are given back)
CREATE INDEX order_items_slot_idx ON order_items (slot_id);


-- ============================================================
-- 3. ORDER_STATUS_HISTORY  (insert only: never UPDATE or DELETE)
-- ============================================================
CREATE TABLE order_status_history (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id     BIGINT       NOT NULL,
    from_status  VARCHAR(20),                          -- NULL for the first row
    to_status    VARCHAR(20)  NOT NULL,
    changed_by   VARCHAR(50)  NOT NULL,                -- 'user:1', 'system', 'webhook'
    reason       VARCHAR(200),
    changed_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT order_status_history_order_fk  FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT order_status_history_from_ck   CHECK (from_status IN ('PENDING_PAYMENT', 'PAYMENT_PROCESSING',
                                                                     'PAID', 'EXPIRED', 'CANCELLED')),
    CONSTRAINT order_status_history_to_ck     CHECK (to_status IN ('PENDING_PAYMENT', 'PAYMENT_PROCESSING',
                                                                 'PAID', 'EXPIRED', 'CANCELLED'))
);

CREATE INDEX order_status_history_order_idx ON order_status_history (order_id);