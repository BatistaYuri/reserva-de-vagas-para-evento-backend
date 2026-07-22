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
- Event responses include ID, name, start instant, location, capacity, and available spots.
- Event responses do not expose `reservedCount` or entity metadata directly.
- Looking up a missing event returns `404 Not Found`.
- There are no endpoints for creating, updating, or deleting events.

## Reservations

### Required data and normalization

- A reservation request contains `participantName` and `participantEmail`.
- Both fields are required and must contain non-whitespace text after trimming.
- Participant names have a maximum length of 150 characters.
- Participant e-mail addresses must have a valid Bean Validation e-mail format and a maximum length of 320 characters.
- The request DTO trims the name and e-mail.
- The reservation model trims the name again and stores the e-mail in lowercase using locale-independent normalization.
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

### Participant uniqueness and repeated requests

- The same normalized participant e-mail may have at most one reservation per event.
- The same e-mail may reserve different events.
- E-mail comparison is effectively case-insensitive for reservations created through the application because e-mail is normalized to lowercase before persistence.
- A duplicate reservation for the same event and normalized e-mail returns `409 Conflict`.
- A duplicate attempt does not permanently consume another spot because the capacity update and reservation insert share one transaction and roll back together.
- The current API does not accept or persist an `Idempotency-Key`.
- Repeating a successful request for the same event and participant is rejected as a duplicate; it does not return the original reservation as an idempotent success response.

### Transactional consistency

- Capacity increment, confirmed reservation insertion, and confirmation-notification insertion occur in one PostgreSQL transaction.
- If reservation persistence or notification registration fails, the capacity increment and all other changes from the operation are rolled back.
- RabbitMQ and the notification sender are not called inside the reservation transaction.
- Broker or sender unavailability after commit does not cancel or downgrade a confirmed reservation.

### Query

- Reservations can be queried by their UUID.
- A reservation response contains its ID, event ID, participant name, participant e-mail, status, and creation instant.
- Looking up a missing reservation returns `404 Not Found`.
- There is no endpoint to list reservations.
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
- Full event or duplicate participant reservation: `409 Conflict`.
- The current application relies on Spring's default error representation and `@ResponseStatus` exceptions.
- There is no authentication or authorization in the current API.

## Out of scope in the current implementation

- Administrative event management.
- Participant accounts, authentication, or authorization.
- Explicit HTTP idempotency keys and replaying the original successful response.
- Reservation cancellation, temporary holds, Redis TTLs, and waiting lists.
- Real e-mail or WhatsApp delivery.
- Automatic notification retries, backoff, dead-letter handling, and stale-lock recovery.
- A global structured error contract such as Problem Details.
- Rate limiting, caching, and multi-region coordination.
