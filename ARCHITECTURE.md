# Backend Architecture

This document describes the architecture currently implemented in the backend.

## Stack

- Java 17 and Spring Boot
- Spring MVC and Bean Validation
- Spring Data JPA and Hibernate
- PostgreSQL and Flyway
- Redis through Spring Cache and Spring Data Redis
- RabbitMQ through Spring AMQP
- Maven Wrapper
- JUnit, AssertJ, and Spring Boot Test
- PostgreSQL, Redis, and RabbitMQ Testcontainers

## Runtime processes

The same executable Spring Boot artifact supports two deployment roles:

- `api` profile: starts the web application and exposes controllers.
- `worker` profile: starts as a non-web application, publishes pending notifications, and consumes notification messages.
- `default` profile: enables both roles, primarily for local development and integration tests.

`application-worker.yml` disables the web server and Redis auto-configuration for the worker profile. Profile annotations keep HTTP and cache components out of the worker and queue-processing components out of the API. Redis belongs only to `api | default` and is not required by the worker.

## Main flows

### HTTP flow

```text
Request
  -> Spring MVC
  -> Bean Validation and DTO mapping
  -> controller
  -> service
  -> repository
  -> PostgreSQL
```

- Controllers define routes, status codes, and response DTO mapping.
- Request DTOs validate and trim external input.
- Services coordinate use cases and transactions.
- Repositories isolate JPA queries and native atomic updates.
- Response DTOs prevent JPA entities and internal counters from being exposed directly.

### Event catalog cache flow

```text
GET /api/v1/events
  -> Spring Cache
  -> Redis hit: return cached EventListItemResponse list
  -> Redis miss/error: EventService -> EventRepository -> PostgreSQL
                       -> best-effort Redis write -> response
```

The list cache uses cache-aside semantics. Its single versioned region is
`events:list:v1`, its entry key is `all`, and physical keys receive the
`event-reservation::` prefix. Values are JSON snapshots made only from
`EventListItemResponse`; JPA entities are never cached. The TTL is configurable
and defaults to 60 seconds. Unknown cache regions are not created dynamically.

Redis is an optimization, not a source of truth. Cache read failures behave as
misses, and write or eviction failures are logged without connection details and
do not fail the HTTP operation. PostgreSQL errors continue to propagate normally.
The detail route `GET /api/v1/events/{eventId}` is not cached because it exposes
the numeric capacity and available spots, which change after every reservation.

### Authentication flow

```text
POST /auth/register -> AuthController -> AuthService -> UserRepository -> PostgreSQL
POST /auth/login    -> AuthController -> AuthService -> password verification -> JwtService
Protected request   -> Spring Security JWT filter -> validated subject UUID -> controller
```

Authentication is stateless. The API does not create an HTTP session and expects the access token in `Authorization: Bearer <token>` on every protected request. The resource-server filter validates the HS256 signature, issuer, expiration, and UUID-shaped `sub` claim before the request reaches a controller. The `sub` claim is the authenticated user ID.

Password hashes use Spring Security's delegating encoder with PBKDF2. Passwords, hashes, and access tokens are not returned by the user-registration representation or written to application logs.

### HTTP rate limiting

```text
Authenticated/public request
  -> route policy and user/IP identity
  -> atomic Redis counter with TTL
  -> allowed request or 429 Too Many Requests
```

The API applies one distributed fixed-window rate limit after JWT authentication
to all `/api/v1/**` routes. It uses the authenticated JWT subject when available
or the client IP otherwise. Identities are SHA-256 hashed before they become
Redis key components.

The default is 60 requests per identity in a one-minute window. The limit, the
window, and the entire feature are configurable.

Rejected requests return `429 Too Many Requests` and `Retry-After`. Redis
increments and initial TTL assignment run atomically in one Lua script, so API
instances share the same counter. Redis remains an availability-supporting
component rather than a source of business truth: rate-limit Redis failures are
fail-open and emit a sanitized warning.

`X-Forwarded-For` is ignored by default to prevent clients from selecting their
own rate-limit identity. It may be enabled only when the API is behind a trusted
proxy that replaces or sanitizes that header.

### Reservation transaction

```text
ReservationService transaction
  -> load authenticated user profile
  -> conditional event capacity update
  -> insert confirmed reservation
  -> insert pending e-mail notification
  -> commit all changes together
```

Capacity is consumed with one conditional PostgreSQL update:

```sql
UPDATE events
SET reserved_count = reserved_count + 1
WHERE id = :eventId
  AND reserved_count < capacity
RETURNING reserved_count = capacity;
```

The returned boolean distinguishes a regular reservation from the atomic transition that consumes the last spot. No returned row means full or missing; a subsequent existence query distinguishes those cases. The operation runs under `READ_COMMITTED`; PostgreSQL row-update serialization and the conditional predicate prevent overbooking.

The reservation, capacity increment, and notification record share the transaction opened by `ReservationService.create`. Any persistence failure rolls back all three effects. This is a transactional-outbox-style design: the durable notification record is committed with the business operation, while RabbitMQ publication happens later.

When the update consumes the last spot, `EventCapacityService` publishes an
internal `EventSoldOutEvent` inside the reservation transaction. A transactional
listener evicts the catalog entry only in `AFTER_COMMIT`. A rollback therefore
does not invalidate the cache. Redis eviction is outside the business transaction;
its failure cannot roll back or downgrade a confirmed reservation.

There is a small consistency window between the PostgreSQL commit and Redis
eviction. A process failure in that window may leave `available: true` cached
until the TTL expires. Even then, reservation correctness is unchanged because
only the atomic PostgreSQL update decides whether a spot can be consumed.

### Notification flow

```text
PostgreSQL PENDING notification
  -> scheduled batch publisher
  -> RabbitMQ direct exchange
  -> durable queue
  -> consumer
  -> atomic PROCESSING acquisition
  -> channel-specific sender
  -> SENT or FAILED
```

The scheduled publisher selects a bounded page of `PENDING` notifications ordered by creation time and publishes each notification ID. Publisher confirmations are required before publication is considered successful. A broker failure leaves the database record pending for a later scheduler run.

Queue delivery may be duplicated. Before sending, the consumer atomically changes a notification from `PENDING` or `RETRY` to `PROCESSING`. Messages for records in another state do not trigger another send. Invalid message identifiers are rejected without requeueing.

The acquisition uses one PostgreSQL `UPDATE ... RETURNING` statement that both
changes the status and returns the channel, destination, and payload needed by
the sender. The acquisition transaction commits before external delivery starts;
the worker does not reload the notification after acquiring it.

The current sender simulates e-mail delivery by logging the notification ID. Successful sends transition the record to `SENT`; expected or unexpected sender failures transition it to `FAILED` with a sanitized error value.

There is currently no automatic transition from `FAILED` to `RETRY`, no retry backoff, and no recovery process for stale `PROCESSING` records. Exactly-once delivery to an external provider is not guaranteed because a process can fail after the provider accepts a message but before `SENT` is persisted.

## Modules

```text
src/main/java/com/yuri/eventreservation/
├── auth/
│   ├── config/
│   ├── controller/
│   ├── dto/
│   ├── exception/
│   └── service/
├── ratelimit/
├── user/
│   ├── exception/
│   ├── model/
│   ├── repository/
│   └── service/
├── event/
│   ├── cache/
│   ├── controller/
│   ├── dto/
│   ├── exception/
│   ├── model/
│   ├── repository/
│   └── service/
├── reservation/
│   ├── controller/
│   ├── dto/
│   ├── exception/
│   ├── model/
│   ├── repository/
│   └── service/
└── notification/
    ├── config/
    ├── model/
    ├── queue/
    ├── repository/
    ├── sender/
    ├── service/
    └── worker/
```

The code is organized by business feature rather than by one global technical layer.

`reservation` does not access `EventRepository` or `UserRepository` directly. It asks the `event` module for capacity through `EventCapacityService` and obtains the notification snapshot through the `user` module's `UserProfileService`. Notification delivery depends on the replaceable `NotificationSender` interface and selects an implementation by `NotificationChannel`.

## Persistence

PostgreSQL is the source of truth. Flyway creates and evolves the schema; Hibernate uses `ddl-auto: validate`.

Redis stores only a disposable snapshot of the event list. It does not store or
coordinate capacity, reservations, users, authentication, or notification state.

### Event

An event contains a UUID, name, start instant, location, positive capacity, reserved count, and creation instant. Database checks keep the reserved count between zero and capacity. Available spots are derived as `capacity - reserved_count`.

### User

A user contains a UUID, name, normalized unique e-mail, PBKDF2 password hash, and creation instant. Authentication compares credentials without exposing whether a particular e-mail is registered.

### Reservation

A reservation contains a UUID, event ID, user ID, status, and creation instant. It references both an event and a user and is currently always created as `CONFIRMED`. Participant name and e-mail are not duplicated in the reservation.

The unique constraint on `(event_id, user_id)` is the final protection against the same user reserving the same event more than once.

### Notification

A notification contains a UUID, reservation ID, channel, destination, template, JSON payload, processing status, timestamps, and the last sanitized error. It references a reservation.

The unique constraint on `(reservation_id, channel, template)` prevents registering more than one equivalent confirmation for a reservation. The Java model includes `EMAIL` and `WHATSAPP`, but the current database constraint permits only `EMAIL`.

## HTTP API

The API currently exposes:

```text
POST /api/v1/auth/register
POST /api/v1/auth/login
GET  /api/v1/events
GET  /api/v1/events/{eventId}
POST /api/v1/events/{eventId}/reservations
GET  /api/v1/reservations
GET  /api/v1/reservations/{reservationId}
GET  /api/v1/health
```

Registration, login, health, and event catalog routes are public. Reservation routes require a valid JWT. The JWT subject is a user UUID; reservation creation derives ownership exclusively from this subject, and reservation lookup filters by both reservation ID and authenticated user ID.

The event list returns ID, name, start instant, location, and boolean `available`.
It does not return `capacity`, `availableSpots`, or `reservedCount`. The event
detail retains `capacity` and `availableSpots` and does not expose `reservedCount`.

The reservation creation request has no body. Reservation responses do not expose user ID, participant name, or participant e-mail. `ReservationService` obtains the user's name and normalized e-mail through the `user` module's `UserProfileService` capability only to create the immutable notification destination and payload within the reservation transaction.

The reservation list route returns only reservations owned by the authenticated
user, ordered from newest to oldest. An owner with no reservations receives an
empty list.

Expected domain exceptions use Spring `@ResponseStatus`. There is no global Problem Details handler in the current implementation.

The public health endpoint belongs only to the API and default profiles. It reports that the HTTP application is running and does not inspect PostgreSQL, Redis, RabbitMQ, or external services.

## Configuration and local runtime

Application configuration is supplied through environment variables with local defaults for PostgreSQL, RabbitMQ, Redis, the HTTP port, and notification publishing settings. Redis uses `REDIS_HOST`, `REDIS_PORT`, `REDIS_CONNECT_TIMEOUT`, `REDIS_COMMAND_TIMEOUT`, and `EVENT_CATALOG_CACHE_TTL`. JWT configuration uses `JWT_ISSUER`, `JWT_SECRET`, and `JWT_ACCESS_TOKEN_TTL`; the secret is required and must be Base64 representing at least 256 bits. Rate limiting uses `RATE_LIMIT_ENABLED`, `RATE_LIMIT_TRUST_FORWARDED_FOR`, `RATE_LIMIT_WINDOW`, and `RATE_LIMIT_LIMIT`.

`docker-compose.yml` defines PostgreSQL, Redis, RabbitMQ, API, and worker services. The API waits for the local Redis healthcheck, while the worker has no Redis dependency. API and worker use the same image with different active profiles. Security controllers, JWT configuration, the filter chain, and cache infrastructure exist only in `api | default`; the non-web `worker` profile creates none of them. `Dockerfile.worker` builds the application and runs the resulting JAR as a non-root user; despite its name, the profile can be overridden for the API service.

Cache failures emit sanitized warning logs containing only the operation and cache
name. Cache hit/miss counters and latency metrics are not currently instrumented;
production observability should add them before tuning the default TTL.

## Tests and validation

The test suite includes:

- entity-level normalization and derived-value tests;
- Flyway, schema, constraint, and seed-data integration tests;
- event repository and HTTP tests;
- Redis cache hit, miss, JSON, TTL, eviction, fallback, profile, rollback, and
  concurrency tests;
- reservation persistence, service, HTTP, rollback, and concurrent-request tests;
- notification persistence, publishing, consumer, delivery, and pending-publication tests;
- API and worker profile tests.
- Redis-backed HTTP rate-limit, identity-isolation, and fail-open tests.

PostgreSQL-dependent behavior is tested against PostgreSQL Testcontainers. Event
cache behavior is tested with a Redis container, including a separate unavailable
Redis context. Broker publishing is tested with RabbitMQ Testcontainers.

Project checks:

```bash
./mvnw test
./mvnw package
git diff --check
```
