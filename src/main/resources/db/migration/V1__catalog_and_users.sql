-- V1: catalog and users
-- Creates the first 3 tables: users, activities, slots

-- ============================================================
-- 1. USERS
-- ============================================================
CREATE TABLE users (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email       VARCHAR(255) NOT NULL,
    full_name   VARCHAR(100) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Same email cannot be used twice, ignoring upper/lower case
-- (Sara@test.com and sara@test.com count as the same)
CREATE UNIQUE INDEX users_email_uq ON users (lower(email));


-- ============================================================
-- 2. ACTIVITIES
-- ============================================================
CREATE TABLE activities (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name              VARCHAR(120)  NOT NULL,
    price             NUMERIC(10,2) NOT NULL,          -- price per person
    duration_minutes  INT           NOT NULL,
    max_per_booking   INT           NOT NULL,
    active            BOOLEAN       NOT NULL DEFAULT true,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT activities_name_uq             UNIQUE (name),
    CONSTRAINT activities_price_ck            CHECK (price >= 0),
    CONSTRAINT activities_duration_ck         CHECK (duration_minutes > 0),
    CONSTRAINT activities_max_per_booking_ck  CHECK (max_per_booking >= 1)
);


-- ============================================================
-- 3. SLOTS  (most important table)
-- ============================================================
CREATE TABLE slots (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    activity_id  BIGINT      NOT NULL,
    starts_at    TIMESTAMPTZ NOT NULL,
    ends_at      TIMESTAMPTZ NOT NULL,
    capacity     INT         NOT NULL,   -- total spots
    available    INT         NOT NULL,   -- free spots left

    CONSTRAINT slots_activity_fk       FOREIGN KEY (activity_id) REFERENCES activities (id),
    CONSTRAINT slots_activity_start_uq UNIQUE (activity_id, starts_at),
    CONSTRAINT slots_capacity_ck       CHECK (capacity > 0),
    CONSTRAINT slots_time_ck           CHECK (ends_at > starts_at),

    -- The database itself refuses overbooking:
    -- "available" can never go below 0 or above capacity
    CONSTRAINT slots_available_ck      CHECK (available BETWEEN 0 AND capacity)
);