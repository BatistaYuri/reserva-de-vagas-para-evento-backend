# Backend Architecture

## Overview

Java 17 and Spring Boot REST backend organized by feature:

```text
auth/
event/
health/
notification/
ratelimit/
reservation/
user/
```

Main stack: Spring MVC, Security, Validation, Data JPA, PostgreSQL, Flyway,
Redis, RabbitMQ, Maven, JUnit and Testcontainers.

The same artifact supports:

- `api`: HTTP API, security, cache and rate limiting;
- `worker`: notification publishing and consumption, without web or Redis;
- `default`: both roles for local development and integration tests.

## Request flow

```text
HTTP -> security/rate limit -> controller -> DTO -> service -> repository -> PostgreSQL
```

- Controllers handle HTTP and DTO mapping.
- DTOs define the API contract and validation.
- Services coordinate use cases and transactions.
- Repositories isolate persistence and atomic database operations.
- JPA entities are never exposed through HTTP.
- Cross-feature access uses explicit capabilities, such as
  `EventCapacityService` and `UserProfileService`.

## Persistence and consistency

PostgreSQL is the source of truth. Flyway owns the schema and Hibernate uses
`ddl-auto: validate`.

Reservation creation runs in one transaction:

```text
load user profile
-> atomically claim event capacity
-> insert confirmed reservation
-> insert pending notification
-> commit
```

Capacity is claimed by a conditional PostgreSQL update that increments
`reserved_count` only while it is below `capacity`. Database constraints remain
the final guarantees for capacity, user uniqueness, foreign keys and statuses.
The application does not use in-memory locks.

## Redis

Redis has two API-only responsibilities:

- cache `GET /api/v1/events` for 60 seconds by default;
- share rate-limit counters across API instances.

The event detail route is not cached. A reservation that consumes the last spot
evicts the list cache after the database transaction commits.

Both features are fail-open: Redis errors do not fail catalog reads,
reservations or otherwise valid HTTP requests. PostgreSQL still decides
reservation correctness.

Rate limiting applies one fixed-window policy to `/api/v1/**`: 60 requests per
minute by default. Authenticated requests use the JWT subject; public requests
use the client IP. Identities are hashed before storage. Rejections return `429`
with `Retry-After`.

`X-Forwarded-For` is ignored unless explicitly enabled for a deployment behind
a trusted proxy.

## Authentication

Authentication is stateless:

```text
register -> persist PBKDF2 password hash
login -> verify password -> issue HS256 JWT
protected request -> validate JWT -> use UUID subject
```

JWT validation checks signature, issuer, expiration and UUID subject. Passwords,
hashes and tokens are not logged or returned where they do not belong.

## Notifications

Reservation and pending notification are committed together. External work
happens afterward:

```text
PostgreSQL PENDING
-> scheduled publisher
-> RabbitMQ
-> consumer
-> atomic PROCESSING acquisition
-> sender
-> SENT or FAILED
```

Queue messages contain only notification IDs. Persisted state prevents
concurrent duplicate processing. RabbitMQ delivery may repeat, and exactly-once
external delivery is not guaranteed across the send/commit failure window.

## Configuration

Important environment variables:

- database: `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`;
- Redis: `REDIS_HOST`, `REDIS_PORT`, timeouts and
  `EVENT_CATALOG_CACHE_TTL`;
- JWT: `JWT_ISSUER`, `JWT_SECRET`, `JWT_ACCESS_TOKEN_TTL`;
- rate limit: `RATE_LIMIT_ENABLED`, `RATE_LIMIT_WINDOW`,
  `RATE_LIMIT_LIMIT`, `RATE_LIMIT_TRUST_FORWARDED_FOR`;
- RabbitMQ and notification publisher settings.

See `application.yml`, `application-worker.yml` and `docker-compose.yml` for
defaults and local runtime wiring.

## Verification

Integration tests use PostgreSQL, Redis and RabbitMQ Testcontainers where the
real infrastructure behavior matters.

```bash
./mvnw test
./mvnw package
git diff --check
```
