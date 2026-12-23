ALTER TABLE wallet_ledger
    ADD COLUMN IF NOT EXISTS journal_id UUID;

UPDATE wallet_ledger
SET journal_id = id
WHERE journal_id IS NULL;

ALTER TABLE wallet_ledger
    ALTER COLUMN journal_id SET NOT NULL;

CREATE INDEX IF NOT EXISTS idx_wallet_ledger_journal_id
    ON wallet_ledger (journal_id);
