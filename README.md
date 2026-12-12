# MeowPay: send treats

A small, end-to-end slice of a (fictional) cat wallet: **cats send treats to each other**.
A real Spring Boot service on MySQL behind a small React UI. Treats are the currency
and are indivisible.

What you can do in the UI:
- **pick a cat** from a searchable dropdown (type part of a name; it stays usable with
  hundreds of cats) or **add a cat** in a dialog that previews its collar tag (it starts
  with 0 treats),
- for the selected cat: **send treats** to another cat, **add treats**, or **take treats out**,
- see success or a clear error, and the cat's activity, naming the jars involved ("Sent from
  Luna to Oliver", "Taken out of Luna's jar"; taken-out amounts in red, declines crossed out),
- **remove a cat**: if its jar is not empty, the confirm step asks which cat should get the
  treats, sends them there, then removes it (an only cat must get a companion first).

## Architecture

```
 Browser ──► React + TS (Vite)            frontend/
               │  same origin: /api is proxied (Vite in dev, nginx in Docker)
               ▼
            Spring Boot 3.5 (Java 21)      backend/  com.meowpay.*
              controller   HTTP only: map DTOs, headers, status codes
              service      business rules and transactions
                TransferService ─► TransferProcessor (@Transactional)
                                     ├─ lock both cats (SELECT … FOR UPDATE, by id order)
                                     ├─ update balances
                                     ├─ insert transfer (idempotency key UNIQUE)
                                     └─ insert ledger entries (debit + credit)
                TopUpService ─► TopUpProcessor (@Transactional): lock cat, credit, top_up + ledger
                WithdrawalService ─► WithdrawalProcessor (@Transactional): lock cat, check, debit
                                     or decline, withdrawal + ledger
                CatService: create, get, list, soft delete (locks the cat)
                ActivityService: merges transfers and top-ups for one cat
              repository   Spring Data JPA; read-model records in repository/projection
              entity       JPA entities, never returned by controllers
              dto          request/response records; mapper converts entity → dto
              exception    ErrorCode, problem-details handler
               ▼
            MySQL 8.4 / InnoDB (one Flyway migration, V1__schema.sql)
              cats · transfers · top_ups · withdrawals · ledger_entries
```

## Run it from a clean clone

**Prerequisites:** Docker with Compose v2. Ports 5173, 8080 and 3306 must be free.

```bash
git clone <this repo> meowpay && cd meowpay
docker compose up --build
```

Open **http://localhost:5173**. Five cats are seeded (Whiskers 500, Mittens 300, Luna 250,
Oliver 100, Shadow 50). Try the full flow: add a cat, add treats to it, send some to another
cat, take some out, then remove it.

The API is documented at **http://localhost:8080/swagger-ui.html** (OpenAPI JSON at
`/v3/api-docs`), where every endpoint can be tried out. The first build downloads Maven and npm dependencies
and takes a few minutes.

Stop with `Ctrl+C`; `docker compose down -v` also deletes the database volume (resets the data).
If you ran an earlier version of this repo, reset its database once first
(`docker compose down -v`, or drop and recreate the `meowpay` schema): the five migrations
V1–V5 were folded into one `V1__schema.sql` before release, and Flyway refuses a database
built from the old ones. When running from an IDE or Maven, also run `./mvnw clean` once, so
stale copies of the old migration files in `target/` are not picked up.

### Run for development (hot reload)

Extra prerequisites: JDK 21 and Node 20+.

```bash
docker compose up -d db                       # MySQL only
cd backend && ./mvnw spring-boot:run          # API on :8080 (Windows cmd: mvnw.cmd)
cd frontend && npm ci && npm run dev          # UI on :5173, proxies /api to :8080
```

If you started the full stack before, stop its backend and frontend first (`docker compose stop backend frontend`) so the ports are free.

### Profiles: dev and prod

The backend has two Spring profiles. Shared settings are in `application.yml`; the
differences are in `application-dev.yml` and `application-prod.yml`.

| | `dev` (the default) | `prod` |
|---|---|---|
| How it is chosen | no profile set (IDE, `mvnw spring-boot:run`), or `SPRING_PROFILES_ACTIVE=dev` as in `docker-compose.yml` | `SPRING_PROFILES_ACTIVE=prod` |
| Database settings | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, with defaults matching `docker-compose.yml` | the same variables, all required, no defaults |
| Dropped `meowpay` database | recreated on connect (`createDatabaseIfNotExist=true`), then rebuilt by Flyway | never created; the database must exist |
| API docs and Swagger UI | on | off (404) |
| Logs | readable console text | one JSON object per line (ECS) |
| Health (`/actuator/health`, `/liveness`, `/readiness`) | status and details | status only (UP/DOWN) |

Readiness includes the database, so "ready" means able to serve requests. Actuator exposes
only health, and nginx forwards only `/api/`, so `/actuator` is never reachable from outside.

### Deploy to production

`docker-compose.prod.yml` runs prebuilt images from a registry (CI builds and pushes them):

```bash
cp .env.example .env        # registry, tag and long random passwords; .env is gitignored
docker compose -f docker-compose.prod.yml --env-file .env up -d
```

Only the frontend publishes a port (`HTTP_PORT`, default 80); put a TLS-terminating proxy or
load balancer in front of it. The database sits on an internal network with no internet access
and no published port. Every service has a health check (the backend's calls the readiness
probe), restarts on failure, has memory limits and rotated logs. The backend and frontend run
with read-only filesystems, and the backend as a non-root user with all capabilities dropped.
Startup is ordered by health: database, then backend, then frontend.


### Run the tests

```bash
cd backend && ./mvnw verify          # needs Docker running: tests use a real MySQL via Testcontainers
cd frontend && npm ci && npm test    # Vitest + Testing Library
cd frontend && npm run build         # type-check + production build
```

## API

All errors are [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem details with an extra
stable `code` field. Clients switch on `code`, never on the text.

| Method & path | Success | Notes |
|---|---|---|
| `GET /api/cats` | 200 `[{id, name, balance}]` | Sorted by name; removed cats are not listed |
| `GET /api/cats/{id}` | 200 `{id, name, balance}` | 404 `CAT_NOT_FOUND` for unknown or removed cats |
| `POST /api/cats` `{name}` | 201 `{id, name, balance: 0}` | Name is normalized (see below); 409 `CAT_NAME_TAKEN` |
| `DELETE /api/cats/{id}` | 204 | Soft delete; 409 `CAT_HAS_BALANCE` unless the balance is 0 |
| `POST /api/cats/{id}/top-ups` `{amount}` + `Idempotency-Key` | 201 `{id, catId, amount, createdAt}` | Add treats. `amount` 1–1,000,000; replays carry `Idempotent-Replayed: true` |
| `POST /api/cats/{id}/withdrawals` `{amount}` + `Idempotency-Key` | 201 `{id, catId, amount, status, createdAt}` | Take treats out. 422 `INSUFFICIENT_FUNDS` if the jar holds less (recorded, body has `withdrawalId`); replays as above |
| `POST /api/transfers` `{fromCatId, toCatId, amount}` + `Idempotency-Key` | 201 transfer | 422 `INSUFFICIENT_FUNDS` if declined; replays carry `Idempotent-Replayed: true` |
| `GET /api/cats/{id}/activity?limit=20` | 200 items, newest first | `type` `TRANSFER`, `TOP_UP` or `WITHDRAWAL`, with cat names; includes declines; `limit` 1–100 |

| `code` | HTTP | When |
|---|---|---|
| `VALIDATION_FAILED` | 400 | Missing field, amount ≤ 0 or over the top-up cap, bad `limit`. Includes `errors[{field, message}]` |
| `MALFORMED_REQUEST` | 400 | Not JSON, or a non-integer amount such as `1.5` or `"100"` |
| `INVALID_IDEMPOTENCY_KEY` | 400 | Header missing, blank, over 64 chars or non-printable |
| `INVALID_CAT_NAME` | 400 | Empty after normalizing, over 50 characters, or characters outside the allowlist |
| `CAT_NOT_FOUND` | 404 | Unknown or removed cat (as sender, recipient, or in a URL) |
| `IDEMPOTENCY_CONFLICT` | 409 | Key already used with a different payload |
| `CAT_NAME_TAKEN` | 409 | Name already used, case-insensitively, including by a removed cat |
| `CAT_HAS_BALANCE` | 409 | Removing a cat that still has treats |
| `SELF_TRANSFER` | 422 | Sender equals recipient |
| `INSUFFICIENT_FUNDS` | 422 | Balance too low for a transfer or withdrawal. The decline is recorded; body includes `transferId` or `withdrawalId` |

Examples (bash; on Windows PowerShell use `curl.exe`):

```bash
curl http://localhost:8080/api/cats

curl -X POST http://localhost:8080/api/cats -H 'Content-Type: application/json' -d '{"name":"Pumpkin"}'
# → 201 {"id":6,"name":"Pumpkin","balance":0}

curl -X POST http://localhost:8080/api/cats/6/top-ups \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: pumpkin-topup-1' -d '{"amount":100}'
# → 201 {"id":"…","catId":6,"amount":100,"createdAt":"…"}; same command again adds nothing

curl -X POST http://localhost:8080/api/cats/6/withdrawals \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: pumpkin-out-1' -d '{"amount":30}'
# → 201 {"id":"…","catId":6,"amount":30,"status":"COMPLETED","createdAt":"…"}

curl -X DELETE http://localhost:8080/api/cats/6
# → 409 CAT_HAS_BALANCE while treats are left; 204 once the jar is empty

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

curl "http://localhost:8080/api/cats/6/activity?limit=5"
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

## What I'd do next

1. Authentication, with the sender taken from the principal, and idempotency keys scoped per
   client with an expiry window.
2. Database-enforced append-only ledger: `REVOKE UPDATE, DELETE` for the app role, or a
   trigger.
3. A shorter `innodb_lock_wait_timeout` and a clear 503 + retry contract if a lock wait is
   too long.
4. A scheduled reconciliation job that alerts if any `balance ≠ SUM(ledger)`.
5. Top-ups and withdrawals backed by a funding account (the other side of each `TOP_UP` and
   `WITHDRAWAL` entry) and a real payment provider, with per-cat and per-day limits.
6. Cursor pagination for activity, metrics (transfer rate, declines, lock wait time) and an
   outbox for downstream events.
7. A Playwright E2E test of the send flow, and a basic CI workflow running both test suites.

## AI usage

Built with Claude Code as the coding agent. See [AI_WORKFLOW.md](AI_WORKFLOW.md) for what was
delegated, what went wrong and how it was verified. Conventions for agents are in
[CLAUDE.md](CLAUDE.md).
