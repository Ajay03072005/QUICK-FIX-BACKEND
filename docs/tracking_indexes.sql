-- Optional performance indexes for Quick-Fix Real-Time Tracking
-- Safe to run on TiDB Cloud / MySQL 8+ after Hibernate ddl-auto=validate startup.
-- Note: Existing BOOKING_TRACKING_POINTS schema already works without altering columns.

CREATE INDEX IF NOT EXISTS idx_tracking_booking_recorded
    ON booking_tracking_points (booking_id, recorded_at);

CREATE INDEX IF NOT EXISTS idx_tracking_booking_id_desc
    ON booking_tracking_points (booking_id, id);

CREATE INDEX IF NOT EXISTS idx_booking_provider_status
    ON service_bookings (provider_id, status);

CREATE INDEX IF NOT EXISTS idx_booking_customer_status
    ON service_bookings (customer_id, status);
