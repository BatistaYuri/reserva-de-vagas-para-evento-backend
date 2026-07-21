package com.yuri.eventreservation.reservation.model;
import java.time.Instant;
import java.util.Locale;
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

	@Column(name = "participant_name", nullable = false, length = 150)
	private String participantName;

	@Column(name = "participant_email", nullable = false, length = 320)
	private String participantEmail;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ReservationStatus status;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected Reservation() {
	}

	public Reservation(UUID eventId, String participantName, String participantEmail, Instant createdAt) {
		this.id = UUID.randomUUID();
		this.eventId = Objects.requireNonNull(eventId, "eventId must not be null");
		this.participantName = normalizeName(participantName);
		this.participantEmail = normalizeEmail(participantEmail);
		this.status = ReservationStatus.CONFIRMED;
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
	}

	private static String normalizeName(String name) {
		return Objects.requireNonNull(name, "participantName must not be null").trim();
	}

	private static String normalizeEmail(String email) {
		return Objects.requireNonNull(email, "participantEmail must not be null")
				.trim()
				.toLowerCase(Locale.ROOT);
	}

	public UUID getId() {
		return id;
	}

	public UUID getEventId() {
		return eventId;
	}

	public String getParticipantName() {
		return participantName;
	}

	public String getParticipantEmail() {
		return participantEmail;
	}

	public ReservationStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
