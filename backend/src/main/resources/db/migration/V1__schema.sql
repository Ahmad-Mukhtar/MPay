-- The whole schema in one migration: tables, keys, indexes, CHECK constraints and the demo cats.
-- MySQL 8.4 / InnoDB. Flyway applies this once; later schema changes go in new V<n> files.
--
-- Treats are indivisible, so every amount is a BIGINT count of treats (no fractions or floats).
-- The CHECK constraints repeat the service-layer rules on purpose: if a bug ever slips past
-- the application, the database still refuses to store an impossible state.
-- UUIDs are CHAR(36) so ids stay readable in the mysql client and in logs.
-- Idempotency keys and request hashes use a binary collation: MySQL's default collation is
-- case-insensitive, which would make "Key-ABC" and "key-abc" the same key and replay one
-- client's request to another.

-- Deleting a cat is a soft delete: its row, history and ledger entries stay for audit and
-- reconciliation. Only a cat with a zero balance can be deleted, so no treats are stranded.
-- Deleted names stay reserved by the UNIQUE index (MySQL has no partial indexes).
CREATE TABLE cats (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    name       VARCHAR(50)  NOT NULL,
    -- Cached running balance. It is the row we lock while moving treats and must always
    -- equal SUM(ledger_entries.amount) for this cat.
    balance    BIGINT       NOT NULL,
    created_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    deleted_at DATETIME(6)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_cats_name UNIQUE (name),
    CONSTRAINT chk_cats_balance_non_negative CHECK (balance >= 0),
    CONSTRAINT chk_cats_deleted_empty CHECK (deleted_at IS NULL OR balance = 0)
) ENGINE = InnoDB;

-- One row per transfer request that reached a money decision (COMPLETED or DECLINED).
-- Also the idempotency store: the key is unique and the request hash detects key reuse
-- with a different payload. History is read per cat, newest first, from either side.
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
    INDEX idx_transfers_from_created (from_cat_id, created_at),
    INDEX idx_transfers_to_created (to_cat_id, created_at),
    CONSTRAINT fk_transfers_from_cat FOREIGN KEY (from_cat_id) REFERENCES cats (id),
    CONSTRAINT fk_transfers_to_cat FOREIGN KEY (to_cat_id) REFERENCES cats (id),
    CONSTRAINT chk_transfers_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_transfers_not_self CHECK (from_cat_id <> to_cat_id),
    CONSTRAINT chk_transfers_status CHECK (status IN ('COMPLETED', 'DECLINED')),
    CONSTRAINT chk_transfers_failure_code CHECK (
        (status = 'COMPLETED' AND failure_code IS NULL)
        OR (status = 'DECLINED' AND failure_code IS NOT NULL))
) ENGINE = InnoDB;

-- Top-ups: treats a cat's human adds. An append-only record that doubles as the idempotency
-- store, plus one TOP_UP ledger entry.
CREATE TABLE top_ups (
    id              CHAR(36)     NOT NULL,
    idempotency_key VARCHAR(64)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_hash    VARCHAR(64)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    cat_id          BIGINT       NOT NULL,
    amount          BIGINT       NOT NULL,
    created_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_top_ups_idempotency_key UNIQUE (idempotency_key),
    INDEX idx_top_ups_cat_created (cat_id, created_at),
    CONSTRAINT fk_top_ups_cat FOREIGN KEY (cat_id) REFERENCES cats (id),
    CONSTRAINT chk_top_ups_amount_positive CHECK (amount > 0)
) ENGINE = InnoDB;

-- Withdrawals: treats a cat's human takes out of the jar. Like transfers, a decline (not
-- enough treats) is recorded too, so a retry with the same key always gets the same answer.
CREATE TABLE withdrawals (
    id              CHAR(36)     NOT NULL,
    idempotency_key VARCHAR(64)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_hash    VARCHAR(64)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    cat_id          BIGINT       NOT NULL,
    amount          BIGINT       NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    failure_code    VARCHAR(32)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_withdrawals_idempotency_key UNIQUE (idempotency_key),
    INDEX idx_withdrawals_cat_created (cat_id, created_at),
    CONSTRAINT fk_withdrawals_cat FOREIGN KEY (cat_id) REFERENCES cats (id),
    CONSTRAINT chk_withdrawals_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_withdrawals_status CHECK (status IN ('COMPLETED', 'DECLINED')),
    CONSTRAINT chk_withdrawals_failure_code CHECK (
        (status = 'COMPLETED' AND failure_code IS NULL)
        OR (status = 'DECLINED' AND failure_code IS NOT NULL))
) ENGINE = InnoDB;

-- Double-entry ledger: for every cat, balance = SUM(amount). Append-only: the application never
-- updates or deletes these rows. Every entry references exactly what caused it: nothing
-- (OPENING, a seeded starting balance), a top-up, a withdrawal, or a transfer (a DEBIT for the
-- sender and a CREDIT for the recipient).
CREATE TABLE ledger_entries (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    cat_id        BIGINT       NOT NULL,
    transfer_id   CHAR(36)     NULL,
    top_up_id     CHAR(36)     NULL,
    withdrawal_id CHAR(36)     NULL,
    amount        BIGINT       NOT NULL,
    entry_type    VARCHAR(16)  NOT NULL,
    created_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_ledger_cat FOREIGN KEY (cat_id) REFERENCES cats (id),
    CONSTRAINT fk_ledger_transfer FOREIGN KEY (transfer_id) REFERENCES transfers (id),
    CONSTRAINT fk_ledger_top_up FOREIGN KEY (top_up_id) REFERENCES top_ups (id),
    CONSTRAINT fk_ledger_withdrawal FOREIGN KEY (withdrawal_id) REFERENCES withdrawals (id),
    CONSTRAINT chk_ledger_shape CHECK (
        (entry_type = 'OPENING'
            AND transfer_id IS NULL AND top_up_id IS NULL AND withdrawal_id IS NULL AND amount > 0)
        OR (entry_type = 'TOP_UP'
            AND transfer_id IS NULL AND top_up_id IS NOT NULL AND withdrawal_id IS NULL AND amount > 0)
        OR (entry_type = 'WITHDRAWAL'
            AND transfer_id IS NULL AND top_up_id IS NULL AND withdrawal_id IS NOT NULL AND amount < 0)
        OR (entry_type = 'DEBIT'
            AND transfer_id IS NOT NULL AND top_up_id IS NULL AND withdrawal_id IS NULL AND amount < 0)
        OR (entry_type = 'CREDIT'
            AND transfer_id IS NOT NULL AND top_up_id IS NULL AND withdrawal_id IS NULL AND amount > 0))
) ENGINE = InnoDB;

-- Demo cats so the UI has someone to send treats to. Each starting balance is backed by an
-- OPENING ledger entry, which keeps balance = SUM(ledger_entries.amount) true from the start.
INSERT INTO cats (name, balance) VALUES
    ('Whiskers', 500),
    ('Mittens',  300),
    ('Luna',     250),
    ('Oliver',   100),
    ('Shadow',    50);

INSERT INTO ledger_entries (cat_id, amount, entry_type)
SELECT id, balance, 'OPENING' FROM cats;
