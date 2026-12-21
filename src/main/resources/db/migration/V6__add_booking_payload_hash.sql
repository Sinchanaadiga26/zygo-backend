ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS payload_hash VARCHAR(64);

CREATE UNIQUE INDEX IF NOT EXISTS ux_bookings_idempotency_key
    ON bookings (idempotency_key)
    WHERE idempotency_key IS NOT NULL;