# CLAUDE.md — MeowPay "Send Treats" slice

Conventions and commands for AI agents (and humans) working in this repo.

## Scope guard
One thin vertical slice: a cat sends treats to another cat. Anything else goes into the
README under "What I'd do next" — do not build it "just in case".

## Layout
- `backend/` — Java 21, Spring Boot 3.5, Maven wrapper, Flyway, PostgreSQL. Package-by-feature under `com.meowpay` (`cat`, `transfer`, `ledger`, `common`).
- `frontend/` — React + TypeScript (Vite), Vitest + Testing Library.
- `docker-compose.yml` — Postgres + backend + frontend.

## Commands
| What | Command (run from repo root unless noted) |
|---|---|
| Start DB only | `docker compose up -d db` |
| Run backend | `cd backend && ./mvnw spring-boot:run` |
| Backend tests (needs Docker for Testcontainers) | `cd backend && ./mvnw verify` |
| Run frontend dev server | `cd frontend && npm ci && npm run dev` |
| Frontend tests / build | `cd frontend && npm test && npm run build` |
| Whole app | `docker compose up --build` |

## Rules
- Money is `long` minor units ("treats"). Never `double`/`float`/`BigDecimal` for treats.
- Every transfer is one `@Transactional` unit; cat rows are locked with `SELECT ... FOR UPDATE` in ascending id order.
- `transfers` and `ledger_entries` are append-only: no update/delete code paths.
- Controllers stay thin: map DTOs, delegate to services. Entities never leave the service layer.
- Errors go through the global `@RestControllerAdvice` as `ProblemDetail` with a stable `code`.
- Constructor injection only. No dead code, TODOs or commented-out code.
- Comments explain *why*, not *what*.
- Commits: small, conventional (`feat:`, `fix:`, `test:`, `docs:`, `chore:`), never squashed.
- Never claim something works without running the build/tests.
