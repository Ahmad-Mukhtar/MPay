# CLAUDE.md — MeowPay "Send Treats" slice

Conventions and commands for AI agents working on this repo.

## Scope guard
A small vertical slice: create and remove cats, add and take out treats, send treats between
cats, see activity. Anything else goes into the README under "What I'd do next" — do not build it
"just in case".

## Layout
- `backend/` — Java 21, Spring Boot 3.5, Maven wrapper, Flyway, MySQL 8.4. Package-by-layer under `com.meowpay`: `controller`, `service` (+ `service/model`), `repository` (+ `projection`), `entity`, `dto/request`, `dto/response`, `mapper`, `exception`, `config`, `util`.
- `frontend/` — React + TypeScript (Vite), Vitest + Testing Library.
- `docker-compose.yml` — MySQL + backend + frontend.

## Commands
| What | Command (run from repo root unless noted)                                                 |
|---|-------------------------------------------------------------------------------------------|
| Start DB only | `docker compose up -d db`                                                                 |
| Run backend | `cd backend && ./mvnw spring-boot:run`                                                    |
| Backend tests (needs Docker for Testcontainers) | `cd backend && ./mvnw verify`                                                             |
| Run frontend dev server | `cd frontend && npm ci && npm run dev`                                                    |
| Frontend tests / build | `cd frontend && npm test && npm run build`                                                |
| Whole app | `docker compose up --build`                                                               |
| API docs (backend running) | http://localhost:8080/swagger-ui.html                                                     |
| Production | `cp .env.prod`, then `docker compose -f docker-compose.prod.yml --env-file .env up -d` |

## Rules
- Money is `long` minor units ("treats"). Never `double`/`float`/`BigDecimal` for treats.
- Every money change (transfer, top-up, withdrawal, delete) is one `@Transactional` unit; cat rows are locked with `SELECT ... FOR UPDATE`, in ascending id order when there are two.
- `transfers`, `top_ups`, `withdrawals` and `ledger_entries` are append-only: no update/delete code paths. Cats are soft-deleted, and only with a zero balance.
- Invariant: for every cat, `balance = SUM(ledger_entries.amount)`. Tests reconcile it.
- Idempotency-key columns use `ascii_bin`; MySQL's default collation is case-insensitive.
- Migrations are append-only once released: add a new `V<n>__*.sql`, never edit an old one.
- Controllers stay thin: map DTOs, delegate to services. Entities never leave the service layer.
- Errors go through the global `@RestControllerAdvice` as `ProblemDetail` with a stable `code`.
- Profiles: `dev` is the default (local defaults, recreates a dropped database, Swagger on); `prod` needs `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, never creates the database, hides API docs and logs JSON. Shared settings stay in `application.yml`; only real differences go in `application-dev.yml` / `application-prod.yml`.
- Constructor injection only. No dead code, TODOs or commented-out code.
- Never claim something works without running the build/tests. Gate commits on the real exit code (`&&`), never on output piped through `grep`.
