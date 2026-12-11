-- Deleting a cat is a soft delete: its row, transfers and ledger entries stay for audit and
-- reconciliation. Only a cat with a zero balance can be deleted, so no treats are stranded.
-- Deleted names stay reserved by the UNIQUE index (MySQL has no partial indexes).
ALTER TABLE cats
    ADD COLUMN deleted_at DATETIME(6) NULL,
    ADD CONSTRAINT chk_cats_deleted_empty CHECK (deleted_at IS NULL OR balance = 0);
