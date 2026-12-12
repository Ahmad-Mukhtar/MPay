## Decisions and trade-offs

**Money is a `long` count of treats.** Treats are indivisible, so an integer is exact; no
`double` (rounding errors) and no `BigDecimal` (unneeded: there are no fractions or
currencies). The DB uses `BIGINT`. Jackson is configured to reject `1.5` and `"100"` for
integer fields, because by default it silently truncates `1.5` to `1`.

**One transaction, pessimistic row locks in id order.** A transfer is one `@Transactional`
unit in `TransferProcessor`: lock both cats, check the balance, debit, credit, write the
transfer and two ledger entries. Commit or roll back together. Cats are locked with
`SELECT … FOR UPDATE`, **always lower id first**, whichever cat is the sender. So A→B and B→A
running at once queue up instead of deadlocking. The balance check happens while the lock is
held, so nobody can spend the same treats in between.
Alternatives considered:
- *Optimistic locking (`@Version`)* needs retry loops and performs badly on a hot wallet.
- *SERIALIZABLE isolation* also needs retries on serialization failures.
- *A conditional `UPDATE … SET balance = balance - ? WHERE id = ? AND balance >= ?`* is
  correct and lock-light. But the debit, credit and ledger writes read less clearly as one
  unit, and you have to reason about update counts.

Pessimistic locks are the boring, obviously correct choice at this scale. The cost is that
transfers touching the same cat are serialized. A `CHECK (balance >= 0)` in the schema is
there as a backstop. Top-ups and deletes take the same row lock, so all money changes to one
cat are serialized.

On InnoDB the explicit locks matter even more than on Postgres: inserting a ledger row takes a
*shared* lock on the parent `cats` row (foreign-key check). Without the up-front exclusive
lock, two transfers upgrade shared locks and InnoDB kills one with a deadlock (we saw exactly
this in the mutation check, see AI_WORKFLOW.md). Isolation is set to READ COMMITTED for the
pool so plain reads never take InnoDB gap locks.

**Idempotency.**
- **How it works:** the client sends an `Idempotency-Key`. The `transfers` row stores the key
  (`UNIQUE`) and a SHA-256 of the payload. A retry with the same key and payload returns the
  stored result: same status, same body, plus `Idempotent-Replayed: true`. Same key with a
  different payload gets 409.
- **Concurrent requests with the same key:** both can miss the initial lookup. The unique
  constraint lets only one insert win. The loser's transaction, balances included, rolls back,
  and `TransferService` answers it with the winner's result. A test sends one key from 16
  threads at once and checks that money moved once.
- **Declined transfers are stored** (status `DECLINED`, no ledger entries), so retrying a
  declined key always says "declined". It never "succeeds later" after the sender is topped
  up, which would surprise the client.
- **Validation errors are not stored:** 400/404/self-transfer never touch money, so the key
  is not used up and the client can fix the request and resend it.
- **Keys are compared case-sensitively.** MySQL's default collation is case-insensitive, which
  would make `Key-ABC` and `key-abc` the same key and hand one client another client's
  result. The key and hash columns use `ascii_bin`; a test covers it.
- **Top-ups and withdrawals use the same design** (their own table as the store, same
  replay/conflict rules, same race recovery, shared in `IdempotencyRaceRecovery`). The cat id
  from the URL is part of the payload hash, so reusing a key for another cat is a conflict.
  Keys are scoped per operation: the same key on a top-up and on a withdrawal are two
  different requests.
- **Withdrawals record declines, like transfers.** Taking out more than the jar holds is
  stored as `DECLINED` and answered 422, so retrying that key later, after a top-up, still says
  "declined" instead of silently succeeding.
- **Frontend:**
  - Transfers, top-ups and withdrawals (including "take out all" in the remove flow) go
    through one hook, `useIdempotentSubmit`. The Send/Add/Take out tab panels stay mounted
    when hidden, so switching tabs never drops a key whose outcome is still unknown.
  - Each submit attempt gets a new UUID key, and submit is disabled while a request is in
    flight, so a double-click cannot double-send.
  - If the outcome is **unknown** (network failure or 5xx), the form keeps the key, and
    pressing Send again is a safe retry rather than a second transfer. Any definitive answer
    (2xx/4xx) or any edit to the form clears it.

**Ledger.**
- **Records and ledger:** `transfers`, `top_ups` and `withdrawals` are the business and audit
  records. `ledger_entries` is double-entry for transfers: −amount for the sender and +amount
  for the recipient per completed transfer. A top-up writes one `TOP_UP` entry, a completed
  withdrawal one negative `WITHDRAWAL` entry; each seeded balance has an `OPENING` entry. A
  CHECK constraint ties each entry type to exactly the reference it needs.
- **The invariant:** for every cat, `balance = SUM(ledger_entries.amount)`. Reconciliation is
  therefore a single query, and the concurrency tests assert it.
- **Why keep `cats.balance` at all:** it is a cached running balance, so the hot path locks
  one row instead of summing history.
- **Append-only:** money tables are append-only in code (entities are Hibernate `@Immutable`,
  and there are no update or delete paths). CHECK constraints enforce the shape of each row.
- **Top-ups and withdrawals have no counter-entry.** In a real system the treats would come
  from (or go to) a funding or payment-provider account, and that account would be the other
  side of the entry. Here they enter and leave the system, so conservation is checked as
  "total after = total before + top-ups − withdrawals".

**Removing a cat is a soft delete, allowed only with an empty jar.** The server never
moves treats as a side effect of a delete; the UI makes the two steps explicit instead: the
user picks a cat to give the treats to, one button sends them as a normal idempotent transfer
and then deletes. Treats stay in the system rather than being taken out. If the delete fails
after the transfer (more treats arrived meanwhile), the treats already sent stay with the
other cat and the user simply removes again. `deleted_at` is set and the
row stays, so the ledger, transfers and other cats' activity keep pointing at a real cat and
reconciliation still covers it. Refusing non-zero balances means no treats are ever stranded
(a CHECK `deleted_at IS NULL OR balance = 0` backs this up). The delete locks the cat row
like a transfer does: a transfer to that cat either commits first (and the delete is refused)
or waits and then finds the cat gone. A deterministic test holds a top-up open and checks the
delete waits for it. Removed names stay reserved, because MySQL has no partial unique index;
that is the simple, safe choice for an audit trail.

**Cat names are normalized before they are checked.** NFKC (so a full-width `Ｌｕｎａ` is `Luna`),
trim, collapse inner whitespace, then a length check and an allowlist (letters, marks, digits,
space, `'`, `-`, `.`, starting with a letter or digit). Validating the raw input and storing a
normalized one would let invisible or look-alike names through. Uniqueness is case-insensitive
(MySQL's default collation), so `luna` cannot impersonate `Luna`.

**Picking a cat: searchable dropdown, not a list or a native select.** A sidebar list makes the
page grow with every cat. A native `<select>` keeps the page short but means scrolling a long
list, and it can only jump by first letter. The picker is a WAI-ARIA combobox: type to filter,
arrow keys and Enter to pick, Escape to close, with the list scrolling inside a fixed height.
The Send form's "To" field uses the same picker. Past a few thousand cats the next step would
be server-side search (`GET /api/cats?query=`) instead of loading every cat.

**Activity merges three sources.** The feed reads the newest `limit` transfers, top-ups and
withdrawals and merges them in memory. That is exact: the newest N overall are always among the
newest N of each kind.

**Activity scrolls inside its panel, with "Show older" rather than page numbers.** The list
is about seven rows tall and scrolls on its own, so the page length never depends on how busy
a cat is. Page numbers fit poorly with a feed that grows at the top: page 2 shifts every time a
new entry arrives. "Show older activity" asks for 20 more, up to the API's limit of 100;
beyond that needs cursor pagination (see below).

**Add a cat uses the native `<dialog>`.** `showModal()` gives focus trapping, Escape to close
and an inert page behind it without a library. The form is mounted only while the dialog is
open, so each opening starts empty.

**MySQL everywhere, including tests (no H2).** The behaviour under test is InnoDB row
locking, duplicate-key handling, collations and CHECK constraints; H2 emulates those
differently. Testcontainers runs the same `mysql:8.4` as Compose. The test container keeps
its data directory on tmpfs: on Docker Desktop, fsync stalls of several seconds made
single inserts slow enough to hit lock-wait timeouts. tmpfs removes disk latency only, not
any locking behaviour. (The project started on PostgreSQL 16 and moved to MySQL on request.)

**Layered packages.** `controller`, `service` (+ `service/model` for commands, outcomes and
value objects), `repository` (+ `projection`), `entity`, `dto/request`, `dto/response`,
`mapper`, `exception`, `config`, `util`. Controllers only see DTOs; entities stay in services.

**Logging.** Spring Boot's structured ECS JSON logs. Each transfer outcome is logged once,
*after* commit, with ids, amount, status and the replay flag. Request bodies and idempotency
keys are not logged. Expected business errors are logged at INFO without stack traces;
only unexpected exceptions log a stack trace.

**Spring Boot 3.5, hand-written pom.** The brief fixes Boot 3.x. start.spring.io only offers
4.x now, so the pom targets the latest 3.5 release and uses the Maven wrapper (no Maven install
needed).

## Skipped, and why

The brief asks for one slice done carefully. Each of these is real work that would dilute it:

- **Authentication and authorization.** The UI lets you "send as" any cat. In production the
  sender would come from the authenticated principal, never from the request body.
- **Payment-provider integration for top-ups and withdrawals.** "Add treats" and "Take out"
  just change the cat's balance; there is no card, funding account or settlement.
- **Restoring removed cats, renaming cats.**
- **Multi-currency and fees.** There is one indivisible unit and no fee ledger accounts.
- **Rate limiting.**
- **Pagination beyond a simple `limit`.** Activity returns the newest 1–100 items.
- **Websockets and live push.** The UI refreshes after each action.
- **Mobile app, Kubernetes, CI pipelines.**
- **A browser E2E suite.** The UI was exercised in a browser against the real backend
  (create cat → add treats → send → remove); automated coverage is component tests plus
  backend integration tests.
