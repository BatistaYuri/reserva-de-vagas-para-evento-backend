\set ON_ERROR_STOP on

DO $validation$
DECLARE
    load_test_users INTEGER;
    total_reservations INTEGER;
    total_notifications INTEGER;
BEGIN
    SELECT COUNT(*)
    INTO load_test_users
    FROM users
    WHERE email LIKE 'loadtest-%@example.test';

    IF load_test_users <> 1000 THEN
        RAISE EXCEPTION 'Expected 1000 load-test users, found %', load_test_users;
    END IF;

    IF (SELECT COUNT(*) FROM users) <> 1000 THEN
        RAISE EXCEPTION 'The isolated database contains unexpected users';
    END IF;

    IF (SELECT COUNT(*) FROM events) <> 3 THEN
        RAISE EXCEPTION 'Expected the three initial events';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM (
            VALUES
                ('00000000-0000-0000-0000-000000000001'::UUID, 3),
                ('00000000-0000-0000-0000-000000000002'::UUID, 50),
                ('00000000-0000-0000-0000-000000000003'::UUID, 1)
        ) AS expected(event_id, expected_reservations)
        JOIN events event ON event.id = expected.event_id
        LEFT JOIN reservations reservation ON reservation.event_id = event.id
        GROUP BY event.id, event.capacity, event.reserved_count, expected.expected_reservations
        HAVING event.capacity <> expected.expected_reservations
            OR event.reserved_count <> expected.expected_reservations
            OR COUNT(reservation.id) <> expected.expected_reservations
            OR event.reserved_count > event.capacity
    ) THEN
        RAISE EXCEPTION 'An event has inconsistent capacity or reservation counts';
    END IF;

    SELECT COUNT(*) INTO total_reservations FROM reservations;
    IF total_reservations <> 54 THEN
        RAISE EXCEPTION 'Expected 54 reservations, found %', total_reservations;
    END IF;

    IF EXISTS (
        SELECT event_id, user_id
        FROM reservations
        GROUP BY event_id, user_id
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'A user has duplicate reservations for an event';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM reservations
        WHERE status <> 'CONFIRMED'
    ) THEN
        RAISE EXCEPTION 'A reservation is not CONFIRMED';
    END IF;

    SELECT COUNT(*) INTO total_notifications FROM notifications;
    IF total_notifications <> 54 THEN
        RAISE EXCEPTION 'Expected 54 notifications, found %', total_notifications;
    END IF;

    IF EXISTS (
        SELECT reservation.id
        FROM reservations reservation
        LEFT JOIN notifications notification ON notification.reservation_id = reservation.id
        GROUP BY reservation.id
        HAVING COUNT(notification.id) <> 1
    ) THEN
        RAISE EXCEPTION 'A reservation does not have exactly one notification';
    END IF;
END
$validation$;

\echo
\echo 'VALIDAÇÃO FINAL DO POSTGRESQL'

SELECT
    event.name,
    event.capacity,
    event.reserved_count,
    COUNT(reservation.id) AS reservations
FROM events event
LEFT JOIN reservations reservation ON reservation.event_id = event.id
GROUP BY event.id, event.name, event.capacity, event.reserved_count
ORDER BY event.capacity;

SELECT
    (SELECT COUNT(*) FROM users) AS users,
    (SELECT COUNT(*) FROM reservations) AS reservations,
    (SELECT COUNT(*) FROM notifications) AS notifications;

\echo 'Resultado: APROVADO'
