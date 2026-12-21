CREATE TABLE IF NOT EXISTS wallet_accounts (
    user_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    available_paise BIGINT NOT NULL DEFAULT 0,
    held_paise BIGINT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS wallet_ledger (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES wallet_accounts(user_id),
    entry_type VARCHAR(24) NOT NULL, -- TOPUP_CREDIT, HOLD, RELEASE, SETTLE_DEBIT, SETTLE_CREDIT, PAYOUT_DEBIT, PENALTY_DEBIT, PENALTY_CREDIT
    amount_paise BIGINT NOT NULL,
    platform_fee_paise BIGINT NOT NULL DEFAULT 0,
    reference_type VARCHAR(32) NOT NULL,
    reference_id VARCHAR(120) NOT NULL,
    idempotency_key VARCHAR(120) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS sos_incidents (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    ride_id UUID NOT NULL REFERENCES rides(id),
    lat DOUBLE PRECISION NOT NULL,
    lng DOUBLE PRECISION NOT NULL,
    notes VARCHAR(500),
    status VARCHAR(24) NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS ride_ratings (
    id UUID PRIMARY KEY,
    ride_id UUID NOT NULL REFERENCES rides(id),
    reviewer_id UUID NOT NULL REFERENCES users(id),
    reviewee_id UUID NOT NULL REFERENCES users(id),
    stars INT NOT NULL CHECK (stars BETWEEN 1 AND 5),
    comment VARCHAR(400),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE(ride_id, reviewer_id, reviewee_id)
);

CREATE TABLE IF NOT EXISTS chat_messages (
    id UUID PRIMARY KEY,
    ride_id UUID NOT NULL REFERENCES rides(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES users(id),
    content VARCHAR(1000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
