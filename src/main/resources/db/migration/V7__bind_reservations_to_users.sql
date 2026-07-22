ALTER TABLE reservations
    ADD COLUMN user_id UUID NOT NULL,
    ADD CONSTRAINT fk_reservations_user FOREIGN KEY (user_id) REFERENCES users (id),
    ADD CONSTRAINT uq_reservations_event_user UNIQUE (event_id, user_id),
    DROP CONSTRAINT uq_reservations_event_participant_email,
    DROP COLUMN participant_name,
    DROP COLUMN participant_email;
