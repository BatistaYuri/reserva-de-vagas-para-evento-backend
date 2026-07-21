CREATE TABLE reservations (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL,
    participant_name VARCHAR(150) NOT NULL,
    participant_email VARCHAR(320) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_reservations_event FOREIGN KEY (event_id) REFERENCES events (id),
    CONSTRAINT uq_reservations_event_participant_email UNIQUE (event_id, participant_email),
    CONSTRAINT chk_reservations_status CHECK (status = 'CONFIRMED')
);
