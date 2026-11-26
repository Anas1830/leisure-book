-- R__seed_dev_data.sql
-- Test data for development.
-- Flyway runs this file again every time it changes.
-- Last refreshed: 2026-11-26   (change this date to create new slots)

-- ============================================================
-- 1. USERS  (Sara gets id 1, Omar gets id 2)
-- ============================================================
INSERT INTO users (email, full_name) VALUES
    ('sara@test.com', 'Sara Ali'),
    ('omar@test.com', 'Omar Khan')
ON CONFLICT DO NOTHING;


-- ============================================================
-- 2. ACTIVITIES
-- ============================================================
INSERT INTO activities (name, price, duration_minutes, max_per_booking) VALUES
    ('Trampoline Park',     50.00, 60, 10),
    ('Escape Room',        120.00, 60,  6),
    ('Kids Cooking Class',  90.00, 90,  4)
ON CONFLICT (name) DO NOTHING;


-- ============================================================
-- 3. SLOTS
-- Every activity at 10:00, 12:00, 14:00, 16:00, 18:00 Dubai time,
-- for the next 14 days. 3 activities x 14 days x 5 times = 210 rows.
-- ============================================================
INSERT INTO slots (activity_id, starts_at, ends_at, capacity, available)
SELECT a.id,
       (t.today + d + make_time(h, 0, 0)) AT TIME ZONE 'Asia/Dubai',
       ((t.today + d + make_time(h, 0, 0)) AT TIME ZONE 'Asia/Dubai')
           + make_interval(mins => a.duration_minutes),
       20,
       20
FROM activities a
CROSS JOIN (SELECT (now() AT TIME ZONE 'Asia/Dubai')::date AS today) t   -- today's date in Dubai
CROSS JOIN generate_series(0, 13)     AS d    -- day 0 (today) to day 13
CROSS JOIN generate_series(10, 18, 2) AS h    -- hours 10, 12, 14, 16, 18
ON CONFLICT (activity_id, starts_at) DO NOTHING;