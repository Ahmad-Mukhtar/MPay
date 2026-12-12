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
(`docker compose down -v`, or drop and recreate the `meowpay` schema).

### Run for development (hot reload)

Extra prerequisites: JDK 21 and Node 20+.

```bash
docker compose up -d db                       # MySQL only
./mvnw spring-boot:run          # API on :8080 (Windows cmd: mvnw.cmd)
npm ci && npm run dev          # UI on :5173, proxies /api to :8080
```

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

Readiness includes the database, so "ready" means able to serve requests. Actuator exposes
only health, and nginx forwards only `/api/`, so `/actuator` is never reachable from outside.

### Deploy to production

`docker-compose.prod.yml` runs prebuilt images from a registry (CI builds and pushes them):

```bash
cp .env.example .env        # registry, tag and long random passwords; .env is gitignored
docker compose -f docker-compose.prod.yml --env-file .env up -d
```

### Run the tests

```bash
./mvnw verify          # needs Docker running: tests use a real MySQL via Testcontainers
npm ci && npm test    # Vitest + Testing Library
npm run build         # type-check + production build
```

## API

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
