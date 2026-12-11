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

## Things the AI caught that are easy to miss
- **Jackson silently truncates `1.5` to `1`** for a `long` field by default (and accepts
  `"100"` as a number). For money that is a bug, so both coercions are disabled in
  `application.yml` and covered by a parameterized test.
- **Timestamp precision breaks byte-identical replays.** Java's clock can be finer than
  Postgres's microseconds, so the first response and a replay read back from the DB could
  differ. `createdAt` is truncated to microseconds before saving; the replay test compares the
  two response bodies byte-for-byte.

## How the AI's work was verified
- Every backend behaviour has an integration test against **real Postgres (Testcontainers)**,
  not H2 or mocks.
- **Mutation check on the locking:** the `@Lock(PESSIMISTIC_WRITE)` annotation was removed
  temporarily and the concurrency tests re-run. They failed as they should: 20 of 20
  transfers draining a 50-treat cat "succeeded" (expected 5), and the system total grew from
  1200 to 1715 treats (lost updates creating money). The `balance >= 0` CHECK did not catch
  it, because each stale write was still non-negative, which shows the lock is what actually
  protects the money. The annotation was then restored from git.
- Structured log output was inspected in the test run to confirm the JSON fields.

## (Ahmad) Review notes
- What I read line by line:
- What I changed or pushed back on:
- What I would do differently:
