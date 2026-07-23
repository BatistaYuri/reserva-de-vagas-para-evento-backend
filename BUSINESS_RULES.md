# Business Rules

This document describes externally observable behavior. Technical design belongs
in `ARCHITECTURE.md`.

## Events

- Events have UUIDs, positive capacity and a reserved count between zero and
  capacity.
- Events are listed by start time.
- The list returns ID, name, start time, location and availability.
- Event detail also returns capacity and available spots.
- Internal counters and entity metadata are not exposed.
- A missing event returns `404`.
- Event management endpoints do not exist.

The initial catalog contains three events:

| Event | Start | Location | Capacity |
|---|---|---|---:|
| Workshop de Arquitetura de Software | 2026-08-15 09:00 America/Sao_Paulo | Online | 3 |
| Meetup de Java & Spring | 2026-08-22 09:00 America/Sao_Paulo | São Paulo/SP | 50 |
| Imersão em Sistemas Distribuídos | 2026-09-05 09:00 America/Sao_Paulo | Florianópolis/SC | 1 |

The event list may be briefly stale because it is cached. Reservation capacity
is always decided by PostgreSQL, never by the cache.

## Users and authentication

- Registration requires name, e-mail and an 8–64 character password.
- Name and e-mail are trimmed; e-mail is normalized to lowercase.
- E-mail is unique. A duplicate returns `409`.
- Passwords are stored only as PBKDF2 hashes.
- Registration returns `201` without password, hash or token.
- Login returns a Bearer JWT; invalid credentials return `401` without revealing
  whether the e-mail exists.
- Access tokens expire after eight hours by default.
- Reservation routes require a valid JWT with a UUID subject.

Refresh tokens, logout revocation, roles and permissions are not implemented.

## Reservations

- The authenticated user can reserve an existing event with available capacity.
- A successful reservation returns `201` with status `CONFIRMED`.
- A missing event returns `404`; a full event returns `409`.
- The same user can reserve an event only once; duplicates return `409`.
- Concurrent requests cannot exceed capacity or create duplicate user
  reservations.
- Capacity consumption, reservation and confirmation-notification registration
  succeed or roll back together.
- RabbitMQ, Redis and the sender are not required for reservation success.
- Repeating a successful request is treated as a duplicate; idempotency keys are
  not supported.

Users can list and retrieve only their own reservations. Looking up a missing or
another user's reservation returns `404`. Responses do not expose participant
data or user IDs.

Cancellation, waiting lists, temporary holds and spot release are not
implemented.

## Confirmation notifications

- Each confirmed reservation creates one pending e-mail notification.
- The notification contains the reservation/event identifiers and participant
  name needed by the confirmation template.
- Publication happens asynchronously through RabbitMQ.
- Duplicate queue messages do not cause concurrent duplicate processing.
- Successful delivery becomes `SENT`; sender failure becomes `FAILED`.
- The current sender only simulates e-mail delivery.

Automatic retries, backoff, stale-processing recovery and exactly-once external
delivery are not implemented.

## Rate limiting

- All `/api/v1/**` routes share one limit: 60 requests per minute by default.
- Authenticated users are limited by JWT subject; public clients by IP.
- Exceeding the limit returns `429 Too Many Requests` with `Retry-After`.
- Redis failure allows the request.
- Limits and the window are configurable.

## HTTP conventions

- Successful reads and login return `200`.
- Registration and reservation creation return `201`.
- Invalid input returns `400`.
- Invalid or missing authentication returns `401`.
- Missing resources return `404`.
- Full events, duplicate users and duplicate reservations return `409`.
- Rate-limit rejection returns `429`.
- Health, event catalog, registration and login are public.
