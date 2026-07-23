# Business Rules

This document describes only the behavior currently implemented in the backend.

## Events

- The backend starts with three fixed events loaded by Flyway:

| Event | Start | Location | Capacity |
|---|---|---|---:|
| Workshop de Arquitetura de Software | 2026-08-15 09:00 America/Sao_Paulo | Online | 3 |
| Meetup de Java & Spring | 2026-08-22 09:00 America/Sao_Paulo | São Paulo/SP | 50 |
| Imersão em Sistemas Distribuídos | 2026-09-05 09:00 America/Sao_Paulo | Florianópolis/SC | 1 |

- Event IDs are UUIDs.
- Event capacity must be greater than zero.
- `reservedCount` must remain between zero and capacity.
- Available spots equal `capacity - reservedCount`.
- Events are listed by start time in ascending order.
- Event list responses include ID, name, start instant, location, and boolean `available`.
- `available` is `true` while `reservedCount < capacity` and `false` when the event is full.
- Event list responses do not expose `capacity`, `availableSpots`, `reservedCount`, or entity metadata.
- Event detail responses include ID, name, start instant, location, capacity, and available spots.
- Event detail responses do not expose `reservedCount` or entity metadata.
- Looking up a missing event returns `404 Not Found`.
- There are no endpoints for creating, updating, or deleting events.

### Event catalog cache

- `GET /api/v1/events` is cached in Redis as one versioned JSON snapshot.
- `GET /api/v1/events/{eventId}` is not cached.
- The list cache TTL defaults to 60 seconds and is configurable.
- PostgreSQL remains the source of truth; Redis is never consulted to authorize or reject a reservation.
- A cache miss or Redis read failure queries PostgreSQL.
- Redis write or eviction failure does not turn a successful catalog read or reservation into an error.
- Reservations that leave at least one spot do not invalidate the list cache because `available` remains `true`.
- The reservation that consumes the last spot schedules cache invalidation only after the reservation transaction commits.
- A rolled-back last-spot attempt does not invalidate the cache.
- After invalidation, the next list request rebuilds the snapshot with `available: false`.
- A brief stale response is possible between database commit and cache eviction, or until TTL expiry if eviction is lost. A subsequent reservation still receives the result enforced by PostgreSQL, including `409 Conflict` when full.

## Users and authentication

### Registration

- `POST /api/v1/auth/register` is public.
- Name, e-mail, and password are required. Name is limited to 150 characters, e-mail to 320 characters, and password to 8–64 characters.
- Names and e-mails are trimmed; e-mails are normalized to lowercase.
- E-mail is unique. Registering an existing normalized e-mail returns `409 Conflict`.
- Passwords are persisted only as PBKDF2 hashes.
- Successful registration returns `201 Created` with ID, name, normalized e-mail, and creation instant. It does not return a password, hash, or token.
- Registration does not authenticate automatically; the client must call the login endpoint.

### Login and access token

- `POST /api/v1/auth/login` is public and accepts e-mail and password.
- Invalid credentials return `401 Unauthorized` without revealing whether the e-mail exists.
- Successful login returns an HS256 JWT access token with token type `Bearer` and lifetime in seconds.
- The JWT `sub` claim contains the user's UUID. Its signature, issuer, expiration, and subject format are validated on protected requests.
- Authentication is stateless; the server does not maintain an authenticated HTTP session.
- Access tokens currently expire after eight hours by default.
- Refresh tokens, logout-based revocation, token deny-lists, roles, and permissions are not implemented.

## Reservations

### Authenticated user

- Reservation endpoints require a valid JWT whose subject is a user UUID.
- A reservation creation request has no body; the client cannot choose a user ID, participant name, or participant e-mail.
- The reservation stores the authenticated user ID and does not duplicate the user's name or e-mail.
- The user's current name and normalized e-mail are copied only to the confirmation notification at reservation creation time.
- Event and reservation route identifiers must be valid UUIDs.

### Creation

- A reservation can be created only for an existing event with an available spot.
- Every successfully created reservation has status `CONFIRMED`.
- Successful creation returns `201 Created` with the reservation representation.
- A successful reservation increments the event's reserved count exactly once.
- Capacity is claimed through an atomic conditional database update; concurrent requests cannot confirm more reservations than the event capacity.
- A missing event returns `404 Not Found`.
- A full event returns `409 Conflict`.
- Invalid request data returns `400 Bad Request`.

### User uniqueness and repeated requests

- The same user may have at most one reservation per event.
- The same user may reserve different events.
- Different users may reserve the same event while capacity remains available.
- A duplicate reservation for the same event and user returns `409 Conflict`.
- A duplicate attempt does not permanently consume another spot because the capacity update and reservation insert share one transaction and roll back together.
- The current API does not accept or persist an `Idempotency-Key`.
- Repeating a successful request for the same event and user is rejected as a duplicate; it does not return the original reservation as an idempotent success response.

### Transactional consistency

- Capacity increment, confirmed reservation insertion, and confirmation-notification insertion occur in one PostgreSQL transaction.
- If reservation persistence or notification registration fails, the capacity increment and all other changes from the operation are rolled back.
- RabbitMQ and the notification sender are not called inside the reservation transaction.
- Redis is not called inside the reservation transaction; last-spot eviction runs after commit.
- Redis unavailability after commit does not cancel or downgrade a confirmed reservation.
- Broker or sender unavailability after commit does not cancel or downgrade a confirmed reservation.

### Query

- Reservations can be queried by their UUID.
- Reservations can be listed by the authenticated user.
- Reservation query responses contain reservation ID, event ID, event name, event start instant, event location, status, and creation instant.
- The reservation list contains only the authenticated user's reservations, ordered from newest to oldest.
- A user without reservations receives an empty list.
- A reservation can be queried only by its owner; an existing reservation belonging to another user returns `404 Not Found`.
- Looking up a missing reservation returns `404 Not Found`.
- There is no cancellation, waiting list, temporary hold, expiration, or spot-release flow.

## Confirmation notifications

### Registration

- Each confirmed reservation registers one `EMAIL` notification with template `RESERVATION_CONFIRMED`.
- The notification destination is the normalized participant e-mail.
- Its JSON payload contains reservation ID, event ID, and participant name.
- New notifications start as `PENDING` and use the reservation creation instant as their creation time.
- A reservation, channel, and template combination is unique, preventing two equivalent confirmation records.

### Publishing

- The worker periodically selects a configured batch of `PENDING` notifications, oldest first.
- RabbitMQ messages contain only the notification UUID.
- Publishing uses a durable direct exchange, durable queue, routing key, and correlated publisher confirmation.
- A publication is counted as successful only after RabbitMQ acknowledges it.
- If publication fails or confirmation times out, the notification remains `PENDING` and a later scheduler execution may publish it again.
- Duplicate queue messages are allowed and must be neutralized by persisted notification state.

### Processing and delivery

```text
PENDING or RETRY -> PROCESSING -> SENT
                              -> FAILED
```

- A consumer accepts only messages whose body is a valid notification UUID.
- Invalid UUID messages are rejected without requeueing.
- Before delivery, a notification is acquired by an atomic transition from `PENDING` or `RETRY` to `PROCESSING`.
- The acquisition returns the persisted delivery data in the same database statement, without reloading the notification.
- Only one concurrent consumer can acquire the same notification.
- A message for a notification that cannot be acquired does not invoke the sender.
- A successful sender result changes `PROCESSING` to `SENT`, fills `sentAt`, and clears its lock and last error.
- A sender failure or unexpected sender exception changes `PROCESSING` to `FAILED`, clears its lock, and stores a sanitized error value.
- The current e-mail sender is simulated: it logs the notification ID and reports success; it does not contact a real e-mail provider.
- The current implementation does not automatically retry `FAILED` notifications.
- The current implementation does not recover notifications left in `PROCESSING` after a worker interruption.
- Persisted state prevents concurrent duplicate sends, but exactly-once delivery to an external provider is not guaranteed across a failure after sending and before persisting `SENT`.

### Channels

- The delivery abstraction selects a sender by notification channel.
- The Java channel enum contains `EMAIL` and `WHATSAPP`.
- The current database schema permits only `EMAIL`, and no WhatsApp sender is implemented.

## HTTP conventions

- `GET /api/v1/health` is public and returns `200 OK` with `{ "status": "UP" }` while the API is running.
- The health endpoint is not loaded by the worker profile and does not report dependency readiness.
- Successful reads: `200 OK`.
- Successful reservation creation: `201 Created`.
- Bean Validation failures and malformed route parameters: `400 Bad Request`.
- Missing event or reservation: `404 Not Found`.
- Full event or duplicate user reservation: `409 Conflict`.
- The current application relies on Spring's default error representation and `@ResponseStatus` exceptions.
- Registration, login, health, and event catalog routes are public; reservation routes require JWT authentication.

### Rate limiting

- Rate limiting runs only in the API/default profiles and uses shared Redis counters.
- Each rate-limit window defaults to one minute and is configurable.
- All `/api/v1/**` routes share a limit of 60 requests per authenticated user, or per client IP for public requests, and window by default.
- Exceeding a limit returns `429 Too Many Requests` with `Retry-After`.
- Rate-limit identities are hashed before storage in Redis.
- `X-Forwarded-For` is ignored by default. It is used only when explicitly enabled for deployment behind a trusted proxy.
- Redis failure causes the rate-limit check to fail open; it does not make an otherwise valid API request fail.
- Rate limiting protects API availability and abuse-sensitive routes; it does not replace authentication, database constraints, or transactional reservation guarantees.

## Out of scope in the current implementation

- Administrative event management.
- Explicit HTTP idempotency keys and replaying the original successful response.
- Reservation cancellation, temporary holds, and waiting lists.
- Real e-mail or WhatsApp delivery.
- Automatic notification retries, backoff, dead-letter handling, and stale-lock recovery.
- A global structured error contract such as Problem Details.
- Cache hit/miss metrics, cache stampede prevention, detail caching, and multi-region cache coordination.
- Multi-region business coordination.
- Refresh tokens and access-token revocation.
