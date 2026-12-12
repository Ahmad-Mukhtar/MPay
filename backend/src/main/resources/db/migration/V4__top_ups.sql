-- Top-ups: treats a cat's human adds. Same shape as transfers: an append-only record that
-- doubles as the idempotency store (binary collation, see V1), plus one TOP_UP ledger entry,
-- so balance = SUM(ledger_entries.amount) keeps holding for every cat.
CREATE TABLE top_ups (
    id              CHAR(36)     NOT NULL,
    idempotency_key VARCHAR(64)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_hash    VARCHAR(64)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    cat_id          BIGINT       NOT NULL,
    amount          BIGINT       NOT NULL,
    created_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_top_ups_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT fk_top_ups_cat FOREIGN KEY (cat_id) REFERENCES cats (id),
    CONSTRAINT chk_top_ups_amount_positive CHECK (amount > 0)
) ENGINE = InnoDB;

CREATE INDEX idx_top_ups_cat_created ON top_ups (cat_id, created_at);

ALTER TABLE ledger_entries
    ADD COLUMN top_up_id CHAR(36) NULL,
    ADD CONSTRAINT fk_ledger_top_up FOREIGN KEY (top_up_id) REFERENCES top_ups (id);

-- Every entry references exactly what caused it: nothing (OPENING), a top-up or a transfer.
ALTER TABLE ledger_entries DROP CHECK chk_ledger_shape;
ALTER TABLE ledger_entries ADD CONSTRAINT chk_ledger_shape CHECK (
    (entry_type = 'OPENING' AND transfer_id IS NULL AND top_up_id IS NULL AND amount > 0)
    OR (entry_type = 'TOP_UP' AND transfer_id IS NULL AND top_up_id IS NOT NULL AND amount > 0)
    OR (entry_type = 'DEBIT' AND transfer_id IS NOT NULL AND top_up_id IS NULL AND amount < 0)
    OR (entry_type = 'CREDIT' AND transfer_id IS NOT NULL AND top_up_id IS NULL AND amount > 0));
