CREATE TABLE IF NOT EXISTS payouts (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    host_account_id    UUID NOT NULL REFERENCES wallet_accounts(user_id),
    journal_id         UUID NOT NULL,
    amount_paise       BIGINT NOT NULL CHECK (amount_paise > 0),
    status             VARCHAR(24) NOT NULL,
    provider_reference VARCHAR(120),
    idempotency_key    VARCHAR(120) NOT NULL UNIQUE,
    failure_reason     TEXT,
    attempt_count      INTEGER NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    next_retry_at      TIMESTAMPTZ,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_payouts_status CHECK (
        status IN ('INITIATED', 'PROCESSING', 'SETTLED', 'FAILED', 'REVERSED')
    )
);

CREATE INDEX IF NOT EXISTS idx_payouts_host_account_id
    ON payouts (host_account_id);

CREATE INDEX IF NOT EXISTS idx_payouts_journal_id
    ON payouts (journal_id);

CREATE INDEX IF NOT EXISTS idx_payouts_retry_queue
    ON payouts (status, next_retry_at)
    WHERE status IN ('INITIATED', 'PROCESSING', 'FAILED');
