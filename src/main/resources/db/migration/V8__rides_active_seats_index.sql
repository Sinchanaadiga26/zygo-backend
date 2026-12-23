CREATE INDEX IF NOT EXISTS idx_rides_active_seats
    ON rides (status, available_seats)
    WHERE status IN ('SCHEDULED', 'IN_PROGRESS') AND available_seats > 0;
