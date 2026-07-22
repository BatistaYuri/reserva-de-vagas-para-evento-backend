# Backend Architecture

This document describes the architecture currently implemented in the backend.

## Stack

- Java 17 and Spring Boot
- Spring MVC and Bean Validation
- Spring Data JPA and Hibernate
- PostgreSQL and Flyway
- RabbitMQ through Spring AMQP
- Maven Wrapper
- JUnit, AssertJ, and Spring Boot Test
- PostgreSQL and RabbitMQ Testcontainers

## Runtime processes

The same executable Spring Boot artifact supports two deployment roles:

- `api` profile: starts the web application and exposes controllers.
- `worker` profile: starts as a non-web application, publishes pending notifications, and consumes notification messages.
- `default` profile: enables both roles, primarily for local development and integration tests.

`application-worker.yml` disables the web server for the worker profile. Profile annotations keep HTTP components out of the worker and queue-processing components out of the API.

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

### Authentication flow

```text
POST /auth/register -> AuthController -> AuthService -> UserRepository -> PostgreSQL
POST /auth/login    -> AuthController -> AuthService -> password verification -> JwtService
Protected request   -> Spring Security JWT filter -> validated subject UUID -> controller
```

Authentication is stateless. The API does not create an HTTP session and expects the access token in `Authorization: Bearer <token>` on every protected request. The resource-server filter validates the HS256 signature, issuer, expiration, and UUID-shaped `sub` claim before the request reaches a controller. The `sub` claim is the authenticated user ID.

Password hashes use Spring Security's delegating encoder with PBKDF2. Passwords, hashes, and access tokens are not returned by the user-registration representation or written to application logs.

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
  AND reserved_count < capacity;
```

The affected-row count distinguishes a successful reservation from a full or missing event. A subsequent existence query distinguishes the latter two cases. The operation runs under `READ_COMMITTED`; PostgreSQL row-update serialization and the conditional predicate prevent overbooking.

The reservation, capacity increment, and notification record share the transaction opened by `ReservationService.create`. Any persistence failure rolls back all three effects. This is a transactional-outbox-style design: the durable notification record is committed with the business operation, while RabbitMQ publication happens later.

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
├── user/
│   ├── exception/
│   ├── model/
│   ├── repository/
│   └── service/
├── event/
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
GET  /api/v1/reservations/{reservationId}
GET  /api/v1/health
```

Registration, login, health, and event catalog routes are public. Reservation routes require a valid JWT. The JWT subject is a user UUID; reservation creation derives ownership exclusively from this subject, and reservation lookup filters by both reservation ID and authenticated user ID.

The reservation creation request has no body. Reservation responses do not expose user ID, participant name, or participant e-mail. `ReservationService` obtains the user's name and normalized e-mail through the `user` module's `UserProfileService` capability only to create the immutable notification destination and payload within the reservation transaction.

Expected domain exceptions use Spring `@ResponseStatus`. There is no global Problem Details handler in the current implementation.

The public health endpoint belongs only to the API and default profiles. It reports that the HTTP application is running and does not inspect PostgreSQL, RabbitMQ, or external services.

## Configuration and local runtime

Application configuration is supplied through environment variables with local defaults for PostgreSQL, RabbitMQ, the HTTP port, and notification publishing settings. JWT configuration uses `JWT_ISSUER`, `JWT_SECRET`, and `JWT_ACCESS_TOKEN_TTL`; the secret is required and must be Base64 representing at least 256 bits.

`docker-compose.yml` defines PostgreSQL, RabbitMQ, API, and worker services. API and worker use the same image with different active profiles. Security controllers, JWT configuration, and the filter chain exist only in `api | default`; the non-web `worker` profile does not create a security filter chain. `Dockerfile.worker` builds the application and runs the resulting JAR as a non-root user; despite its name, the profile can be overridden for the API service.

## Tests and validation

The test suite includes:

- entity-level normalization and derived-value tests;
- Flyway, schema, constraint, and seed-data integration tests;
- event repository and HTTP tests;
- reservation persistence, service, HTTP, rollback, and concurrent-request tests;
- notification persistence, publishing, consumer, delivery, and pending-publication tests;
- API and worker profile tests.

PostgreSQL-dependent behavior is tested against PostgreSQL Testcontainers. Broker publishing is tested with RabbitMQ Testcontainers.

Project checks:

```bash
./mvnw test
./mvnw package
git diff --check
```
