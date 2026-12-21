CREATE TABLE IF NOT EXISTS ride_templates (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    vehicle_id UUID NOT NULL REFERENCES vehicles(id),
    days_of_week VARCHAR(32) NOT NULL, -- MON,TUE,WED,THU,FRI
    departure_time TIME NOT NULL,
    origin_lat DOUBLE PRECISION NOT NULL,
    origin_lng DOUBLE PRECISION NOT NULL,
    dest_lat DOUBLE PRECISION NOT NULL,
    dest_lng DOUBLE PRECISION NOT NULL,
    distance_km DOUBLE PRECISION NOT NULL,
    fare_per_km_paise BIGINT NOT NULL,
    women_only BOOLEAN NOT NULL DEFAULT FALSE,
    auto_accept BOOLEAN NOT NULL DEFAULT TRUE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS rides (
    id UUID PRIMARY KEY,
    host_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    vehicle_id UUID NOT NULL REFERENCES vehicles(id),
    template_id UUID REFERENCES ride_templates(id),
    departure_at TIMESTAMPTZ NOT NULL,
    distance_km DOUBLE PRECISION NOT NULL,
    fare_per_km_paise BIGINT NOT NULL,
    total_seats INT NOT NULL,
    available_seats INT NOT NULL,
    women_only BOOLEAN NOT NULL DEFAULT FALSE,
    auto_accept BOOLEAN NOT NULL DEFAULT TRUE,
    status VARCHAR(24) NOT NULL DEFAULT 'SCHEDULED', -- SCHEDULED, IN_PROGRESS, COMPLETED, CANCELLED
    route_line GEOGRAPHY(LineString, 4326) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_rides_route_gist ON rides USING GIST(route_line);
CREATE INDEX IF NOT EXISTS idx_rides_status_departure ON rides(status, departure_at);

CREATE TABLE IF NOT EXISTS bookings (
    id UUID PRIMARY KEY,
    ride_id UUID NOT NULL REFERENCES rides(id) ON DELETE CASCADE,
    guest_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    pickup_lat DOUBLE PRECISION NOT NULL,
    pickup_lng DOUBLE PRECISION NOT NULL,
    drop_lat DOUBLE PRECISION NOT NULL,
    drop_lng DOUBLE PRECISION NOT NULL,
    seats_booked INT NOT NULL DEFAULT 1,
    fare_paise BIGINT NOT NULL,
    pickup_pin VARCHAR(6) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'CONFIRMED', -- PENDING, CONFIRMED, BOARDED, CANCELLED, NO_SHOW, COMPLETED
    idempotency_key VARCHAR(120) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE(ride_id, guest_id)
);
