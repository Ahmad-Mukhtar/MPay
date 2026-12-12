# AI workflow — how this slice was built

> Draft notes written by the AI agent during the session, for Ahmad to review and edit.
> Everything below happened in this session; nothing is reconstructed or invented.
> Sections marked **(Ahmad)** are for the human reviewer to complete.

## Tools
- **Claude Code** (CLI agent, model Claude Opus 5.5) running locally on Windows with shell,
  file-edit, Docker and Maven/npm access.
- A written brief (`TASK.md`, kept out of the repo) that pins the stack, scope, quality bar
  and working method, plus the assessment PDF.

## How the work was split
| Step | Who |
|---|---|
| Brief, stack choice, scope limits, "plan first" rule | Ahmad (in `TASK.md`) |
| Plan: scope, API contract, data model, transfer algorithm, repo layout, commit plan | AI proposed |
| Four open design choices (store DECLINED transfers, double-entry ledger, Boot 3.5 + Maven, keep the brief out of git) | AI recommended, Ahmad approved all four |
| Implementation, tests, commits | AI, one small commit at a time, running the build/tests before each backend commit after the first slip (see below) |
| Phase 2 direction: switch to MySQL, add/remove cats, add treats, layered packages | Ahmad |
| Phase 2 design calls (soft delete only when empty, idempotent top-ups, activity feed replacing `/transfers` history, package-by-layer) | AI decided and stated them up front |
| Phase 3 direction: remove cats, remove treats, improve the UI, proper add/remove endpoints | Ahmad |
| Phase 3 design calls (withdrawals as their own idempotent resource that records declines, delete still requires an empty jar with a "take out all" step in the UI, GET cat, OpenAPI/Swagger UI, roster + tabs redesign) | AI decided and stated them up front |
| Review of the code and the decisions | **(Ahmad)** |

## Where the AI was wrong or had to change course
These are real events from the session, in order:

1. **Spring Initializr no longer serves Boot 3.x.** The first scaffold request (Boot 3.5.8)
   returned HTTP 400; start.spring.io only offers 4.x now. Because the brief fixes Boot 3.x,
   the pom was written by hand on the latest 3.5 release from Maven Central (3.5.16), and the
   Maven wrapper was generated with a temporary Maven download outside the repo.
2. **Two planned commits merged into one.** The plan had separate commits for the schema (V1)
   and the seed data (V2); both files went into one commit by mistake. Left as is rather than
   rewriting history.
3. **A schema bug committed because only `compile` was run.** `request_hash` was `CHAR(64)` in
   the migration but a `String` (VARCHAR) in the entity; Hibernate's `ddl-auto: validate`
   refused to start. Two commits passed `mvn compile` but were never started against a
   database. Fixed in a separate `fix:` commit by editing V1 (nothing had been released, so
   no corrective migration was needed), and the rule changed to "run the full test suite
   before every backend commit".
4. **Test naming vs. Maven defaults.** The first integration test was named `*IT`, which
   Surefire does not run by default; renamed to `*Test` so `./mvnw verify` runs everything
   with no extra plugin config.
5. **Dead code in a test.** The first draft of the concurrency test had a pointless unused
   constant; removed before the commit.
6. **A React lint warning, fixed the idiomatic way.** The first form reset its state in a
   `useEffect` when the sender changed; `oxlint` flagged `set-state-in-effect`. Replaced by
   remounting the form with `key={sender.id}`, which clears state and the pending key.
7. **A commit with a failing type-check.** The frontend test commit went in although
   `tsc -b` reported two typing errors in the test mocks: the shell chain piped the build
   through `grep`, whose exit code hid the failure. Fixed in a follow-up `fix:` commit
   (`vi.fn<typeof sendTransfer>()`), and the build's exit code is now checked directly.
8. **Header "missing" through the proxy was a false alarm.** A smoke test grepped for
   `Idempotent-Replayed` and found nothing via the Vite proxy; the proxy lowercases header
   names and the grep was case-sensitive. The header was there.

## Phase 2: MySQL, cat management and top-ups
After the first version was finished, Ahmad asked to switch from PostgreSQL to MySQL, to add
creating and removing cats and adding treats, and to reorganize the backend into layers
(controller, service, repository, dto, …). In order, this is what happened:

1. **Layers first, on the old database.** The package-by-feature code was moved into layers
   and the full suite was run on Postgres before touching the database, so the two changes
   could not hide each other's bugs.
2. **MySQL concurrency tests failed with lock-wait timeouts and connection-pool exhaustion.**
   Tests passed one by one but not together; even single-threaded transfers sometimes took
   7–8 s. Instead of raising timeouts, the AI polled `information_schema.innodb_trx` during a
   run and caught INSERTs in state RUNNING (not LOCK WAIT) for 2 s or more: slow fsyncs in the
   MySQL container under Docker Desktop on Windows, worst just after the image pull. Moving
   the test container's data directory to tmpfs fixed it; three full runs then passed
   consistently. A follow-on failure (one test's leftover threads breaking the next test's
   cleanup) was fixed by waiting for the thread pool to terminate.
3. **Mutation check repeated on MySQL.** With the `@Lock` removed, the concurrency tests
   failed again, this time with InnoDB "Deadlock found" on `update cats`: foreign-key checks
   on ledger inserts take shared locks on the cat rows, and two transfers then deadlock
   upgrading them. The lock was restored from git.
4. **An automated security review found a real bug: idempotency keys compared
   case-insensitively.** MySQL's default `utf8mb4_0900_ai_ci` collation made `Key-ABC` and
   `key-abc` the same UNIQUE key, so one client could receive another client's stored
   transfer. A test was written first and failed (the second request came back as a replay
   with the first transfer's id); `ascii_bin` on the key and hash columns fixed it.
5. **The same review flagged a validator/normalizer mismatch in cat names.** `@NotBlank` only
   sees ASCII whitespace while the service stripped Unicode whitespace, so a name of U+3000
   passed validation and would be stored empty; zero-width characters were accepted too.
   Fixed by normalizing first (NFKC, trim, collapse whitespace) and validating the result.
   One of the AI's own new test cases was wrong: it expected a name containing a tab to be
   rejected, but whitespace collapsing turns the tab into a space. The test was changed to
   assert that intended behaviour and to use a real control character (BEL) for rejection.
6. **A concurrency test that proved nothing.** The first "delete races an incoming transfer"
   test started both at once over 20 rounds. With `FOR UPDATE` removed from the delete, it
   still passed: the delete simply always finished first. It was replaced by a deterministic
   test that holds a top-up open on the cat, waits until InnoDB reports the delete in LOCK
   WAIT, then commits. That version passes with the lock and fails without it. Reading
   `innodb_trx` needs the PROCESS privilege, which the app user (rightly) lacks, so the test
   polls through the container's root account.
7. **Another commit with a failing type-check.** The frontend feature and test commits were
   chained with `;` after `npm run build`, so they went in although the build had failed on a
   typing error in a new test. Same mistake as in phase 1, different cause. Fixed in a
   follow-up `fix:` commit; later commits were gated on exit codes with `&&`.

## Phase 3: withdrawals, endpoints and a UI redesign
Ahmad then asked for removing cats and removing treats, a better UI, and proper endpoints for
adding and removing cats and treats. Removing a cat already existed but was only offered once
the jar was empty, which was easy to miss. What happened:

1. **Withdrawals reuse the transfer design rather than a new one.** Like a declined transfer,
   an overdraw is stored as DECLINED, so the same key never "succeeds later". A mixed
   concurrency test (withdrawals and transfers draining one cat from parallel threads) checks
   that exactly the affordable number succeed.
2. **Server rule kept strict for deleting.** Deleting a cat with treats still returns 409;
   the UI turns that into an explicit "Take out all N treats" step before "Remove", instead of
   the server silently destroying treats.
3. **springdoc and the optional header.** The Idempotency-Key header is bound as optional on
   purpose (so a missing key gets our own error code), which would have documented it as
   optional. A small `@IdempotencyKeyHeader` annotation documents it as required; a test reads
   `/v3/api-docs` and checks it.
4. **A planned commit split that could not build.** The AI tried to commit the UI redesign and
   its tests separately, building the first commit with the tests stashed. The build failed:
   `tsc -b` also type-checks the old test files, which no longer matched the new props. Nothing
   was committed; the stash was restored and both went into one commit. Commits were gated on
   the build's exit code this time, so the earlier "commit despite a failing build" mistake did
   not repeat.
5. **Port 8080 was taken by a backend running from IntelliJ** when the AI started the Docker
   stack. The AI did not stop that process (or the MySQL container it may have been using) and
   instead ran a separate verification stack under its own compose project on ports 3307,
   8081 and 5174, with a port-override file kept outside the repo.
6. **Two layout bugs found only in the browser.** At 390 px wide the cat strip showed balances
   but no names: flex items shrink by default, and the ellipsised name's minimum width is 0.
   The first fix attempt (changing the grid columns) did not help; the second (stopping the
   strip items from shrinking) did, confirmed by screenshot. Also, opening the remove
   confirmation moved the big tag, because the header centred its items; it is now
   top-aligned.
7. **A browser-driver timeout, not an app bug.** The first two Playwright actions timed out
   while the page itself responded to the next click; retrying with element references from a
   fresh snapshot worked.

## Phase 4: searchable cat picker
Ahmad pointed out that the sidebar list of cats does not scale (with 100 cats the page gets
long) and asked for a dropdown, plus which approach is better. The AI recommended a searchable
dropdown (combobox) over a native `<select>` and used it for both the cat picker and the Send
form's "To" field. Then:

1. **Checked with 100 real cats.** 95 cats were created through the API on the separate
   verification stack and the picker was used in a browser at 1280 px and 390 px: filtering,
   keyboard selection and sending treats to "Kitty 42" all worked.
2. **A bug the unit tests missed.** Typing into the field straight after the page loaded
   produced "kitty 77Kitty 10" and no matches: the implementation relied on selecting the text
   on focus, and the browser kept the caret at the start instead. The first test written for it
   passed even without the fix, because user-event selects the text when tabbing in; the AI
   changed the test to focus with the caret at the start, confirmed it failed, then fixed the
   picker to start a fresh search on the first keystroke.
3. **Reopening the list did not show the selected cat** (it opened scrolled to the top). It
   now scrolls the selected cat into view once, when the list opens.

## Phase 5: add-cat dialog and a readable, bounded activity feed
Ahmad asked for "Add a cat" to open a dialog, for taken-out amounts in the delete-button red,
for activity entries to name the cats involved, and for the activity list not to make the page
long once a cat has hundreds of entries (scroll or pagination, the AI's choice). The AI chose
an in-panel scroll with a "Show older activity" button over page numbers, because page
boundaries shift as new entries arrive at the top. Then:

1. **The dialog was first committed without a browser check** (a usage limit cut that session
   short), and the AI said so. It was checked the next session at 1280 px and 390 px: open,
   type (the preview tag fills in, and a 48-character name wraps inside the tag), Escape,
   reopen empty, submit (the new cat is selected). With 31 real activity entries the list was
   496 px tall and "Show older" loaded the rest, then disappeared.
2. **A formatting slip.** The AI ran Prettier without the project's style, which added
   semicolons and double quotes to `AddCatForm.tsx` in a commit. It was caught when a test
   edit no longer matched, and fixed in its own `style:` commit; unrelated reflows in other
   files were reverted by hand.
3. **jsdom has no `<dialog>` methods.** The test setup adds `showModal`/`close` stand-ins that
   only toggle `open` and fire `close`; the real behaviour was checked in the browser.

## Phases 6–7: Flyway removed, then restored
Ahmad asked for Flyway to be removed. The AI replaced the migrations with a startup
`schema.sql` + `data.sql`, its own choice, made without asking. Ahmad then asked for the
schema to come from the JPA entities instead, so the AI moved every CHECK, key, index and
collation onto the entities (`@Check`, `@Table`, `columnDefinition`) with `ddl-auto: update`
and a Java seeder, and proved the generated schema against `information_schema`. Ahmad then
asked to go back to Flyway. All four commits were undone with `git revert` (history kept, not
rewritten); the backend is identical to before phase 6. Verified: 82 backend tests pass, and
on a fresh database Flyway applied V1–V5 and seeded the five cats with no errors.

## Phase 8: one migration file
Ahmad asked for a single migration holding the latest schema instead of V1–V5. The AI wrote
`V1__schema.sql` (all tables in their final shape, then the demo-cat seed) and deleted the
old files. Then:

1. **Proved it builds the same database.** In a throwaway MySQL 8.4 container, the old V1–V5
   went into one database and the new V1 into another, and `SHOW CREATE TABLE` was compared
   for every table, ignoring column order. The first comparison differed only in the charset
   tag of CHECK literals (`_latin1` vs `_utf8mb4`), which came from the `mysql` client session;
   with the client set to utf8mb4 all five tables and the seed data were identical.
2. **A stale build, not a bug.** The first test run failed in all 82 tests: Flyway still found
   `V2__seed_cats.sql`, because Maven had left the deleted files in `target/classes`. After
   `./mvnw clean verify` all 82 tests passed. The README now says that existing databases need
   one reset and IDE builds one `clean`.

## Phase 9: dev and prod profiles
Ahmad dropped the `meowpay` database and the app failed with "Unknown database": the URL names
the database, so the connection fails before Flyway can run. On request the AI first only
explained the fix (`createDatabaseIfNotExist=true`, for development only). Ahmad applied it and
then asked for dev and prod profiles. `dev` became the default and keeps that option; `prod`
requires the database settings, never creates the database, turns off the API docs and logs
JSON. Ahmad's own in-progress `docker-compose.prod.yml` was left out of the AI's commits.
Verified: 86 backend tests (4 new profile tests); with the jar, prod without settings refused
to start, prod with settings served the API, returned 404 for the docs and logged JSON, and dev
recreated a dropped database and Flyway rebuilt it.

## Phase 10: Actuator health checks and a production compose file
Ahmad asked for Actuator, a working health check and a production-ready
`docker-compose.prod.yml` (his own draft, which the AI had flagged: a missing `x-logging`
block made it invalid, and its health check needed Actuator). The AI added Actuator exposing
health only, with liveness/readiness probes (readiness includes the database; details shown in
dev, hidden in prod). It checked the runtime image before choosing the probe tool: it has
`curl`. In the compose file it restored the logging block, switched the health check to
`curl -f` on readiness, made the frontend read-only too, and added `.env.example`. Then:

1. **Ran the production file for real** with locally built images on a spare port: all three
   services healthy; the app and API worked through nginx; `/actuator` and `/v3/api-docs`
   were not reachable from outside; the database and backend published no ports; the
   frontend's filesystem was read-only and the database network had no internet access.
2. **Two problems found by running it.** The first start of MySQL spent over two minutes
   initialising on Docker Desktop's disk, longer than the health check's grace period plus
   retries; `start_period` went to 180s, which only stops early failures from counting. And
   on that first run the backend container was attached only to the internal network, so
   nginx could not resolve it; recreating the stack attached both networks, so it was a
   one-off in this machine's older Docker (Engine 25.0.3, Compose 2.24.6), not the file.
3. 90 backend tests passed (4 new health tests).

## Phase 11: removing a cat gives its treats to another cat
Ahmad pointed out that "Take out all treats, then remove" sends treats into the air, and
asked for a transfer first. The confirm step now has a "Give treats to" picker and one button,
"Send N treats and remove X", which sends an idempotent transfer and then deletes. An only cat
cannot give its treats away, so the step explains that and offers only "Keep". Ahmad's large
uncommitted backend refactor was in the working tree at the time, so the AI did not build or
commit any of it, and did not test against his IntelliJ backend (that would have moved treats
in his own data). It verified on a temporary git worktree of the last commit plus only the
changed frontend files: a cat with 60 treats was given to Luna (250 → 310) and soft-deleted,
the transfer was recorded, and every cat still reconciled with the ledger; checked at 1280 px
and 390 px. 76 frontend tests passed.

## Decisions the AI proposed that go slightly beyond the brief's wording
- **Frontend idempotency key reuse on unknown outcomes.** The brief says "one idempotency key
  per submit attempt". The form does that, but if an attempt ends with a network error or
  5xx (the server may have moved the treats), pressing Send again *reuses* that key so the
  retry cannot double-send. Any 2xx/4xx answer or any form edit discards it. Covered by a
  component test.
- **`INVALID_IDEMPOTENCY_KEY` instead of the planned `MISSING_IDEMPOTENCY_KEY`,** because the
  same code also covers keys that are too long or not printable ASCII.

## Things the AI caught that are easy to miss
- **Jackson silently truncates `1.5` to `1`** for a `long` field by default (and accepts
  `"100"` as a number). For money that is a bug, so both coercions are disabled in
  `application.yml` and covered by a parameterized test.
- **Timestamp precision breaks byte-identical replays.** Java's clock can be finer than
  Postgres's microseconds, so the first response and a replay read back from the DB could
  differ. `createdAt` is truncated to microseconds before saving; the replay test compares the
  two response bodies byte-for-byte.

## How the AI's work was verified
- Every backend behaviour has an integration test against a **real database
  (Testcontainers)**, not H2 or mocks: Postgres in phase 1, MySQL 8.4 in phase 2 (64 tests).
- **Mutation check on the locking:** the `@Lock(PESSIMISTIC_WRITE)` annotation was removed
  temporarily and the concurrency tests re-run. They failed as they should: 20 of 20
  transfers draining a 50-treat cat "succeeded" (expected 5), and the system total grew from
  1200 to 1715 treats (lost updates creating money). The `balance >= 0` CHECK did not catch
  it, because each stale write was still non-negative, which shows the lock is what actually
  protects the money. The annotation was then restored from git.
- Structured log output was inspected in the test run to confirm the JSON fields.
- The UI was driven in a real browser (Playwright) against the real backend: a 40-treat
  transfer updated the balance tag and history; a 999-treat transfer showed the friendly
  decline message and a struck-through "Declined" history row; layout checked at 390 px wide.
- The full Docker stack was smoke-tested through nginx with the README's curl examples
  (create, replay with `Idempotent-Replayed: true`, 409 on key reuse, 422 decline).
- A fresh-clone run following only the README (see the final report in the session).
- Phase 2, full Docker stack on MySQL, in a real browser through nginx: create "Pumpkin"
  (0 treats) → add 100 → send 40 and then 60 to Luna → remove Pumpkin after the confirm
  step. Then checked in MySQL: Pumpkin soft-deleted with balance 0, every cat's balance equal
  to its ledger sum, and a transfer to the removed cat answered 404.
- Phase 3: 82 backend tests and 63 frontend tests pass. In the browser, against the full stack:
  create "Biscuit" → add 100 → take out 30 → take out 500 (declined, shown struck through) →
  "Remove Biscuit" offered "Take out all 70 treats" → then removed it. MySQL afterwards: Biscuit
  soft-deleted at 0, withdrawals COMPLETED 30, DECLINED 500, COMPLETED 70, and no cat whose
  balance differs from its ledger. Swagger UI loaded and listed all eight operations. Layout
  checked at 1280 px and 390 px.

## (Ahmad) Review notes
- What I read line by line:
- What I changed or pushed back on:
- What I would do differently:
