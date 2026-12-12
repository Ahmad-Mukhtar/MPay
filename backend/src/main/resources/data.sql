-- Demo cats so the UI has someone to send treats to. Runs on every startup after schema.sql,
-- but seeds only a database that has never had a cat: removed cats are soft-deleted and keep
-- their row, so this never brings seed cats back or adds them twice.
INSERT INTO cats (name, balance)
SELECT seed.name, seed.balance
FROM (VALUES ROW('Whiskers', 500), ROW('Mittens', 300), ROW('Luna', 250), ROW('Oliver', 100), ROW('Shadow', 50))
    AS seed (name, balance)
WHERE NOT EXISTS (SELECT 1 FROM cats);

-- Each starting balance is backed by an OPENING ledger entry, which keeps
-- balance = SUM(ledger_entries.amount) true from the start. Only a cat that was just seeded
-- has a positive balance and no ledger entry at all; every other balance came from entries.
INSERT INTO ledger_entries (cat_id, amount, entry_type)
SELECT c.id, c.balance, 'OPENING'
FROM cats c
WHERE c.balance > 0
  AND NOT EXISTS (SELECT 1 FROM ledger_entries l WHERE l.cat_id = c.id);
