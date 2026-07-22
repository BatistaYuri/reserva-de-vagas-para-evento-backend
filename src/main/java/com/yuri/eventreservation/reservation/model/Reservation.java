package com.yuri.eventreservation.reservation.model;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "reservations")
public class Reservation {

	@Id
	private UUID id;

	@Column(name = "event_id", nullable = false)
	private UUID eventId;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ReservationStatus status;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected Reservation() {
	}

	public Reservation(UUID eventId, UUID userId, Instant createdAt) {
		this.id = UUID.randomUUID();
		this.eventId = Objects.requireNonNull(eventId, "eventId must not be null");
		this.userId = Objects.requireNonNull(userId, "userId must not be null");
		this.status = ReservationStatus.CONFIRMED;
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
	}

	public UUID getId() {
		return id;
	}

	public UUID getEventId() {
		return eventId;
	}

	public UUID getUserId() {
		return userId;
	}

	public ReservationStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
