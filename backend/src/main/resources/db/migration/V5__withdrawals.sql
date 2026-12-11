-- Withdrawals: treats a cat's human takes out of the jar. Same shape as transfers: an
-- append-only record that doubles as the idempotency store, and a decline (not enough treats)
-- is recorded too, so a retry with the same key always gets the same answer.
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
    CONSTRAINT fk_withdrawals_cat FOREIGN KEY (cat_id) REFERENCES cats (id),
    CONSTRAINT chk_withdrawals_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_withdrawals_status CHECK (status IN ('COMPLETED', 'DECLINED')),
    CONSTRAINT chk_withdrawals_failure_code CHECK (
        (status = 'COMPLETED' AND failure_code IS NULL)
        OR (status = 'DECLINED' AND failure_code IS NOT NULL))
) ENGINE = InnoDB;

CREATE INDEX idx_withdrawals_cat_created ON withdrawals (cat_id, created_at);

ALTER TABLE ledger_entries
    ADD COLUMN withdrawal_id CHAR(36) NULL,
    ADD CONSTRAINT fk_ledger_withdrawal FOREIGN KEY (withdrawal_id) REFERENCES withdrawals (id);

-- Every entry references exactly what caused it: nothing (OPENING), a top-up, a withdrawal or
-- a transfer.
ALTER TABLE ledger_entries DROP CHECK chk_ledger_shape;
ALTER TABLE ledger_entries ADD CONSTRAINT chk_ledger_shape CHECK (
    (entry_type = 'OPENING'
        AND transfer_id IS NULL AND top_up_id IS NULL AND withdrawal_id IS NULL AND amount > 0)
    OR (entry_type = 'TOP_UP'
        AND transfer_id IS NULL AND top_up_id IS NOT NULL AND withdrawal_id IS NULL AND amount > 0)
    OR (entry_type = 'WITHDRAWAL'
        AND transfer_id IS NULL AND top_up_id IS NULL AND withdrawal_id IS NOT NULL AND amount < 0)
    OR (entry_type = 'DEBIT'
        AND transfer_id IS NOT NULL AND top_up_id IS NULL AND withdrawal_id IS NULL AND amount < 0)
    OR (entry_type = 'CREDIT'
        AND transfer_id IS NOT NULL AND top_up_id IS NULL AND withdrawal_id IS NULL AND amount > 0));
