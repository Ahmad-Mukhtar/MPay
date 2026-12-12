-- MySQL 8.4 / InnoDB.
-- Treats are indivisible, so every amount is a BIGINT count of treats (no fractions, no floats).
-- The CHECK constraints repeat the service-layer rules on purpose: if a bug ever slips past
-- the application, the database still refuses to store an impossible state.
-- UUIDs are CHAR(36) so ids stay readable in the mysql client and in logs.
-- Idempotency keys and request hashes use a binary collation: MySQL's default collation is
-- case-insensitive, which would make "Key-ABC" and "key-abc" the same key and replay one
-- client's transfer to another.

CREATE TABLE cats (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    name       VARCHAR(50)  NOT NULL,
    -- Cached running balance. It is the row we lock during a transfer and must always
    -- equal SUM(ledger_entries.amount) for this cat.
    balance    BIGINT       NOT NULL,
    created_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_cats_name UNIQUE (name),
    CONSTRAINT chk_cats_balance_non_negative CHECK (balance >= 0)
) ENGINE = InnoDB;

-- One row per transfer request that reached a money decision (COMPLETED or DECLINED).
-- Also the idempotency store: the key is unique and the request hash detects key reuse
-- with a different payload.
CREATE TABLE transfers (
    id              CHAR(36)     NOT NULL,
    idempotency_key VARCHAR(64)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_hash    VARCHAR(64)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    from_cat_id     BIGINT       NOT NULL,
    to_cat_id       BIGINT       NOT NULL,
    amount          BIGINT       NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    failure_code    VARCHAR(32)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_transfers_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT fk_transfers_from_cat FOREIGN KEY (from_cat_id) REFERENCES cats (id),
    CONSTRAINT fk_transfers_to_cat FOREIGN KEY (to_cat_id) REFERENCES cats (id),
    CONSTRAINT chk_transfers_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_transfers_not_self CHECK (from_cat_id <> to_cat_id),
    CONSTRAINT chk_transfers_status CHECK (status IN ('COMPLETED', 'DECLINED')),
    CONSTRAINT chk_transfers_failure_code CHECK (
        (status = 'COMPLETED' AND failure_code IS NULL)
        OR (status = 'DECLINED' AND failure_code IS NOT NULL))
) ENGINE = InnoDB;

-- History is read per cat, newest first, from either side of the transfer.
CREATE INDEX idx_transfers_from_created ON transfers (from_cat_id, created_at);
CREATE INDEX idx_transfers_to_created ON transfers (to_cat_id, created_at);

-- Double-entry ledger: a completed transfer writes a DEBIT (negative) for the sender and
-- a CREDIT (positive) for the recipient. OPENING entries record seeded starting balances,
-- so for every cat: balance = SUM(amount). Append-only: the application never updates or
-- deletes these rows.
CREATE TABLE ledger_entries (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    cat_id      BIGINT       NOT NULL,
    transfer_id CHAR(36)     NULL,
    amount      BIGINT       NOT NULL,
    entry_type  VARCHAR(16)  NOT NULL,
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_ledger_cat FOREIGN KEY (cat_id) REFERENCES cats (id),
    CONSTRAINT fk_ledger_transfer FOREIGN KEY (transfer_id) REFERENCES transfers (id),
    CONSTRAINT chk_ledger_shape CHECK (
        (entry_type = 'OPENING' AND transfer_id IS NULL AND amount > 0)
        OR (entry_type = 'DEBIT' AND transfer_id IS NOT NULL AND amount < 0)
        OR (entry_type = 'CREDIT' AND transfer_id IS NOT NULL AND amount > 0))
) ENGINE = InnoDB;
