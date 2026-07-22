CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    reservation_id UUID NOT NULL,
    channel VARCHAR(20) NOT NULL,
    destination VARCHAR(320) NOT NULL,
    template VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_notifications_reservation FOREIGN KEY (reservation_id) REFERENCES reservations (id),
    CONSTRAINT uq_notifications_reservation_channel_template UNIQUE (reservation_id, channel, template),
    CONSTRAINT chk_notifications_channel CHECK (channel = 'EMAIL'),
    CONSTRAINT chk_notifications_status CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'RETRY', 'FAILED'))
);
