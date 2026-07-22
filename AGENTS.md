# AGENTS.md

## Purpose

Use AI to review, test, and change this repository only when explicitly requested.

Before changing code, read:

- `ARCHITECTURE.md`
- `BUSINESS_RULES.md`

These documents describe the current implementation and are the repository references for architecture and business behavior. Keep them synchronized when an authorized change alters architecture or business rules.

## Project context

This is a Java 17 and Spring Boot REST backend for event reservations. It uses Spring MVC, Bean Validation, Spring Data JPA, PostgreSQL, Flyway, RabbitMQ, Maven, JUnit, AssertJ, and Testcontainers.

The application exposes an event catalog and a reservation flow, protects event capacity under concurrency, prevents duplicate participant reservations, records confirmation notifications transactionally, and processes those notifications asynchronously in a worker.

## Architecture rules

Keep the current flows:

```text
HTTP -> controller -> DTO/validation -> service -> repository -> PostgreSQL
Reservation transaction -> reservation + pending notification
Scheduler -> pending notification publisher -> RabbitMQ -> consumer -> delivery service -> sender
```

- Organize code by feature: `event`, `reservation`, and `notification`.
- Controllers handle HTTP concerns and map DTOs; they do not contain business rules or access repositories.
- DTOs define API input and output; do not expose JPA entities through HTTP.
- Services own use-case coordination, business decisions, and transaction boundaries.
- Repositories own persistence operations and database-specific atomic updates.
- Models represent persisted state and enforce simple normalization or invariants that belong to the entity.
- Keep cross-module dependencies behind an explicit capability when that prevents one module from accessing another module's repository. `ReservationService`, for example, reserves capacity through `EventCapacityService`.
- Use interfaces for Spring Data repositories, cross-module boundaries, and replaceable integrations such as `NotificationSender`; do not create `Service`/`ServiceImpl` pairs by convention.
- PostgreSQL is the source of truth for capacity, reservations, and notification state.
- Flyway owns the schema. Hibernate must continue using schema validation rather than schema creation.
- The API and worker use the same artifact with separate Spring profiles. API-only components use `api | default`; worker-only components use `worker | default`.
- Do not reorganize the architecture without explicit permission.

## Consistency and concurrency rules

- Never implement capacity control as a read-check-write sequence in application memory.
- Preserve the conditional atomic update that increments `reserved_count` only while it is below `capacity`.
- Keep capacity consumption, reservation persistence, and notification registration in one database transaction.
- Preserve the database constraints that enforce capacity ranges, participant uniqueness, foreign keys, notification uniqueness, and valid statuses.
- Treat application checks as user-facing conveniences only; database constraints remain the final concurrent guarantee.
- Do not introduce in-memory locks as the correctness mechanism. The application may run in multiple processes or instances.
- Queue messages contain notification identifiers; PostgreSQL notification state controls whether a message may be processed.
- Do not claim exactly-once external delivery unless the provider and implementation support idempotency across the send/commit failure window.

## Before changing code

1. Read `ARCHITECTURE.md`, `BUSINESS_RULES.md`, and the relevant production code and tests.
2. Check the working tree and preserve user changes.
3. Identify affected endpoints, database constraints, transaction boundaries, profiles, and asynchronous flows.
4. Compare the requested behavior with `BUSINESS_RULES.md`.
5. State any assumption or conflict that could change externally observable behavior.

## Change rules

- Make the smallest complete change that satisfies the request.
- Avoid unrelated refactors, speculative abstractions, and future-facing fields that are not needed yet.
- Preserve existing HTTP contracts and business behavior unless the user explicitly requests a change.
- Do not add, remove, or upgrade Maven dependencies without permission.
- Do not change business rules without permission.
- For an authorized schema change, create a new incremental Flyway migration; never edit an already-applied migration.
- Do not remove or weaken database constraints merely to make application code or tests pass.
- Keep reservation success independent from RabbitMQ or sender availability: notification publishing and delivery happen after the reservation transaction commits.
- Keep participant data out of logs when it is not necessary. Never expose credentials, secrets, connection strings, or `.env` contents.
- Do not create commits, change branches, or push changes unless explicitly requested.

## Tests

Add or update tests for every changed behavior. Cover the success path, expected errors, relevant edge cases, and rollback behavior.

- Follow the existing JUnit and AssertJ patterns.
- Test observable behavior rather than private implementation details.
- Use PostgreSQL Testcontainers for behavior involving JPA, Flyway, transactions, native SQL, or database constraints; do not substitute H2 for those tests.
- Use RabbitMQ Testcontainers when broker declarations, publishing, confirmations, routing, or actual consumption are relevant.
- Verify both returned results and final database state for transactional flows.
- For concurrency changes, synchronize competing operations and assert capacity, uniqueness, response outcomes, and final persisted counts.
- Keep tests independent of execution order and data left by other tests.
- Use mocks or test doubles only when isolating an external boundary is useful.
- Do not remove or weaken tests to make the suite pass.
- Do not change production behavior solely to simplify testing.

Before completion, run the relevant checks:

```bash
./mvnw test
./mvnw package
git diff --check
```

Tests require a working Docker environment because the integration suite uses Testcontainers. If a check cannot run, report the exact limitation.

## Review checklist

Review changes for:

- compliance with `BUSINESS_RULES.md`;
- overbooking and duplicate-reservation races;
- transaction boundaries and rollback behavior;
- notification duplication, acknowledgement, retry, and stuck-processing risks;
- input validation, UUID handling, nullability, and normalized e-mail behavior;
- exposure of participant names, e-mail addresses, database details, or stack traces;
- JPA mappings, native queries, Flyway compatibility, and database constraints;
- correct separation of API and worker profiles;
- controller, service, repository, DTO, model, and sender responsibilities;
- duplicated logic, unclear naming, and deviations from existing project patterns.

Do not propose changes based only on personal style preference.

## Completion report

Report:

- behavior implemented or issues found;
- files and migrations changed;
- tests added or updated;
- commands executed and their results;
- API or business-rule changes, assumptions, remaining risks, and anything not validated.

## Main rule

Implement only what was requested, preserve unrelated behavior and concurrency guarantees, and leave the repository in a verifiable state.
