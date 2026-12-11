-- Treats are indivisible, so every amount is a BIGINT count of treats (no fractions, no floats).
-- The CHECK constraints repeat the service-layer rules on purpose: if a bug ever slips past
-- the application, the database still refuses to store an impossible state.

CREATE TABLE cats (
    id         BIGSERIAL    PRIMARY KEY,
    name       VARCHAR(50)  NOT NULL UNIQUE,
    -- Cached running balance. It is the row we lock during a transfer and must always
    -- equal SUM(ledger_entries.amount) for this cat.
    balance    BIGINT       NOT NULL CHECK (balance >= 0),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- One row per transfer request that reached a money decision (COMPLETED or DECLINED).
-- Also the idempotency store: the key is unique and the request hash detects key reuse
-- with a different payload.
CREATE TABLE transfers (
    id              UUID         PRIMARY KEY,
    idempotency_key VARCHAR(64)  NOT NULL UNIQUE,
    request_hash    CHAR(64)     NOT NULL,
    from_cat_id     BIGINT       NOT NULL REFERENCES cats (id),
    to_cat_id       BIGINT       NOT NULL REFERENCES cats (id),
    amount          BIGINT       NOT NULL CHECK (amount > 0),
    status          VARCHAR(16)  NOT NULL CHECK (status IN ('COMPLETED', 'DECLINED')),
    failure_code    VARCHAR(32),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK (from_cat_id <> to_cat_id),
    CHECK ((status = 'COMPLETED' AND failure_code IS NULL)
        OR (status = 'DECLINED' AND failure_code IS NOT NULL))
);

-- History is read per cat, newest first, from either side of the transfer.
CREATE INDEX idx_transfers_from_created ON transfers (from_cat_id, created_at DESC);
CREATE INDEX idx_transfers_to_created   ON transfers (to_cat_id, created_at DESC);

-- Double-entry ledger: a completed transfer writes a DEBIT (negative) for the sender and
-- a CREDIT (positive) for the recipient. OPENING entries record seeded starting balances,
-- so for every cat: balance = SUM(amount). Append-only: the application never updates or
-- deletes these rows.
CREATE TABLE ledger_entries (
    id          BIGSERIAL    PRIMARY KEY,
    cat_id      BIGINT       NOT NULL REFERENCES cats (id),
    transfer_id UUID         REFERENCES transfers (id),
    amount      BIGINT       NOT NULL CHECK (amount <> 0),
    entry_type  VARCHAR(16)  NOT NULL CHECK (entry_type IN ('OPENING', 'DEBIT', 'CREDIT')),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK ((entry_type = 'OPENING' AND transfer_id IS NULL AND amount > 0)
        OR (entry_type = 'DEBIT'   AND transfer_id IS NOT NULL AND amount < 0)
        OR (entry_type = 'CREDIT'  AND transfer_id IS NOT NULL AND amount > 0))
);

CREATE INDEX idx_ledger_entries_cat ON ledger_entries (cat_id);
