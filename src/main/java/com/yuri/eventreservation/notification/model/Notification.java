package com.yuri.eventreservation.notification.model;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "notifications")
public class Notification {

	@Id
	private UUID id;

	@Column(name = "reservation_id", nullable = false)
	private UUID reservationId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private NotificationChannel channel;

	@Column(nullable = false, length = 320)
	private String destination;

	@Column(nullable = false, length = 100)
	private String template;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "jsonb")
	private String payload;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private NotificationStatus status;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "locked_at")
	private Instant lockedAt;

	@Column(name = "sent_at")
	private Instant sentAt;

	@Column(name = "last_error")
	private String lastError;

	protected Notification() {
	}

	public Notification(
			UUID reservationId,
			NotificationChannel channel,
			String destination,
			String template,
			String payload,
			Instant createdAt) {
		this.id = UUID.randomUUID();
		this.reservationId = Objects.requireNonNull(reservationId, "reservationId must not be null");
		this.channel = Objects.requireNonNull(channel, "channel must not be null");
		this.destination = Objects.requireNonNull(destination, "destination must not be null");
		this.template = Objects.requireNonNull(template, "template must not be null");
		this.payload = Objects.requireNonNull(payload, "payload must not be null");
		this.status = NotificationStatus.PENDING;
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
	}

	public UUID getId() {
		return id;
	}

	public UUID getReservationId() {
		return reservationId;
	}

	public NotificationChannel getChannel() {
		return channel;
	}

	public String getDestination() {
		return destination;
	}

	public String getTemplate() {
		return template;
	}

	public String getPayload() {
		return payload;
	}

	public NotificationStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getLockedAt() {
		return lockedAt;
	}

	public Instant getSentAt() {
		return sentAt;
	}

	public String getLastError() {
		return lastError;
	}
}
