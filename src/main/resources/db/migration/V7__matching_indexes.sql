CREATE INDEX IF NOT EXISTS idx_rides_active_departure
    ON rides (departure_at)
    WHERE status IN ('SCHEDULED', 'IN_PROGRESS') AND available_seats > 0;