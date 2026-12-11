-- Demo cats so the UI has someone to send treats to. Each starting balance is backed by an
-- OPENING ledger entry, which keeps balance = SUM(ledger_entries.amount) true from day one.
INSERT INTO cats (name, balance) VALUES
    ('Whiskers', 500),
    ('Mittens',  300),
    ('Luna',     250),
    ('Oliver',   100),
    ('Shadow',    50);

INSERT INTO ledger_entries (cat_id, transfer_id, amount, entry_type)
SELECT id, NULL, balance, 'OPENING' FROM cats;
