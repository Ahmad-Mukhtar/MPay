# MeowPay: send treats

One thin, end-to-end slice of a (fictional) cat wallet: **one cat sends treats to another**.
A real Spring Boot service with PostgreSQL behind a small React UI. Treats are the currency
and are indivisible.

What you can do in the UI:
- choose the cat you are sending as and see its balance,
- pick a recipient and an amount and send,
- see success or a clear error, and the cat's recent activity, refreshed after every send.

## Architecture

```
 Browser ──► React + TS (Vite)            frontend/
               │  same origin: /api is proxied (Vite in dev, nginx in Docker)
               ▼
            Spring Boot 3.5 (Java 21)      backend/
              controller → service → repository
              TransferService ─► TransferProcessor (@Transactional)
                                   ├─ lock cats (SELECT … FOR UPDATE, by id order)
                                   ├─ update balances
                                   ├─ insert transfer (idempotency key UNIQUE)
                                   └─ insert ledger entries (debit + credit)
               ▼
            PostgreSQL 16 (Flyway migrations)
              cats · transfers · ledger_entries
```

Backend packages are by feature: `cat`, `transfer`, `ledger`, `common` (errors, config).

## Run it from a clean clone

**Prerequisites:** Docker with Compose v2. Ports 5173, 8080 and 5432 must be free.

```bash
git clone <this repo> meowpay && cd meowpay
docker compose up --build
```

Open **http://localhost:5173**. Five cats are seeded (Whiskers 500, Mittens 300, Luna 250,
Oliver 100, Shadow 50). The first build downloads Maven and npm dependencies and takes a few
minutes.

Stop with `Ctrl+C`; `docker compose down -v` also deletes the database volume (resets the data).

### Run for development (hot reload)

Extra prerequisites: JDK 21 and Node 20+.

```bash
docker compose up -d db                       # Postgres only
cd backend && ./mvnw spring-boot:run          # API on :8080 (Windows cmd: mvnw.cmd)
cd frontend && npm ci && npm run dev          # UI on :5173, proxies /api to :8080
```

If you started the full stack before, stop its backend and frontend first (`docker compose stop backend frontend`) so the ports are free.

### Run the tests

```bash
cd backend && ./mvnw verify          # needs Docker running: tests use a real Postgres via Testcontainers
cd frontend && npm ci && npm test    # Vitest + Testing Library
cd frontend && npm run build         # type-check + production build
```

## API

All errors are [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem details with an extra
stable `code` field. Clients switch on `code`, never on the text.

| Method & path | Success | Notes |
|---|---|---|
| `GET /api/cats` | 200 `[{id, name, balance}]` | Sorted by name |
| `GET /api/cats/{id}/transfers?limit=20` | 200 history, newest first | Sent and received, including declined; `limit` 1–100 |
| `POST /api/transfers` + `Idempotency-Key` header | 201 transfer | 422 `INSUFFICIENT_FUNDS` if declined; replays carry `Idempotent-Replayed: true` |

| `code` | HTTP | When |
|---|---|---|
| `VALIDATION_FAILED` | 400 | Missing field, amount ≤ 0, bad `limit`. Includes `errors[{field, message}]` |
| `MALFORMED_REQUEST` | 400 | Not JSON, or a non-integer amount such as `1.5` or `"100"` |
| `INVALID_IDEMPOTENCY_KEY` | 400 | Header missing, blank, over 64 chars or non-printable |
| `CAT_NOT_FOUND` | 404 | Unknown sender, recipient or cat |
| `IDEMPOTENCY_CONFLICT` | 409 | Key already used with a different payload |
| `SELF_TRANSFER` | 422 | Sender equals recipient |
| `INSUFFICIENT_FUNDS` | 422 | Balance too low. The decline is recorded; body includes `transferId` |

Examples (bash; on Windows PowerShell use `curl.exe`):

```bash
curl http://localhost:8080/api/cats

curl -i -X POST http://localhost:8080/api/transfers \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: 4b1f0c2e-demo-1' \
  -d '{"fromCatId":1,"toCatId":2,"amount":25}'
# → 201 {"id":"…","fromCatId":1,"toCatId":2,"amount":25,"status":"COMPLETED","createdAt":"…"}
# Same command again → 201, same body, header Idempotent-Replayed: true; no second debit.
# Same key, different amount → 409 IDEMPOTENCY_CONFLICT.

curl -X POST http://localhost:8080/api/transfers \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: demo-2' \
  -d '{"fromCatId":5,"toCatId":1,"amount":9999}'
# → 422 {"title":"Insufficient funds","code":"INSUFFICIENT_FUNDS","transferId":"…",…}

curl "http://localhost:8080/api/cats/1/transfers?limit=5"
```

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
there as a backstop.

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
- **Frontend:**
  - Each submit attempt gets a new UUID key, and submit is disabled while a request is in
    flight, so a double-click cannot double-send.
  - If the outcome is **unknown** (network failure or 5xx), the form keeps the key, and
    pressing Send again is a safe retry rather than a second transfer. Any definitive answer
    (2xx/4xx) or any edit to the form clears it.

**Ledger.**
- **Two tables:** `transfers` is the business and audit record (who, whom, amount, status,
  key, time). `ledger_entries` is double-entry: −amount for the sender and +amount for the
  recipient per completed transfer, plus an `OPENING` entry per seeded balance.
- **The invariant:** for every cat, `balance = SUM(ledger_entries.amount)`. Reconciliation is
  therefore a single query, and the concurrency tests assert it.
- **Why keep `cats.balance` at all:** it is a cached running balance, so the hot path locks
  one row instead of summing history.
- **Append-only:** both tables are append-only in code (entities are Hibernate `@Immutable`,
  and there are no update or delete paths). CHECK constraints enforce the shape of each row.

**Postgres everywhere, including tests (no H2).** The behaviour under test is Postgres row
locking, unique-violation handling and CHECK constraints; H2 emulates those differently.
Testcontainers runs the same `postgres:16-alpine` as Compose.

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
- **Top-ups and payment-provider integration.** Balances are seeded through `OPENING` ledger
  entries instead.
- **Multi-currency and fees.** There is one indivisible unit and no fee ledger accounts.
- **Rate limiting.**
- **Pagination beyond a simple `limit`.** History returns the newest 1–100 transfers.
- **Websockets and live push.** The UI refreshes after each send.
- **Mobile app, Kubernetes, CI pipelines.**
- **A browser E2E suite.** The UI was exercised manually in a browser against the real
  backend; automated coverage is component tests plus backend integration tests.

## What I'd do next

1. Authentication, with the sender taken from the principal, and idempotency keys scoped per
   client with an expiry window.
2. Database-enforced append-only ledger: `REVOKE UPDATE, DELETE` for the app role, or a
   trigger.
3. `lock_timeout` / statement timeouts, and a clear 503 + retry contract if a lock wait is
   too long.
4. A scheduled reconciliation job that alerts if any `balance ≠ SUM(ledger)`.
5. Top-ups as a second money-in flow, posting `CREDIT` entries against a funding account.
6. Cursor pagination for history, metrics (transfer rate, declines, lock wait time) and an
   outbox for downstream events.
7. A Playwright E2E test of the send flow, and a basic CI workflow running both test suites.

## AI usage

Built with Claude Code as the coding agent. See [AI_WORKFLOW.md](AI_WORKFLOW.md) for what was
delegated, what went wrong and how it was verified. Conventions for agents are in
[CLAUDE.md](CLAUDE.md).
