package com.yuri.eventreservation.event.model;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "events")
public class Event {

	@Id
	private UUID id;

	@Column(nullable = false, length = 150)
	private String name;

	@Column(name = "starts_at", nullable = false)
	private Instant startsAt;

	@Column(nullable = false, length = 150)
	private String location;

	@Column(nullable = false)
	private int capacity;

	@Column(name = "reserved_count", nullable = false)
	private int reservedCount;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected Event() {
	}

	Event(UUID id, String name, Instant startsAt, String location, int capacity,
			int reservedCount, Instant createdAt) {
		this.id = id;
		this.name = name;
		this.startsAt = startsAt;
		this.location = location;
		this.capacity = capacity;
		this.reservedCount = reservedCount;
		this.createdAt = createdAt;
	}

	public int getAvailableSpots() {
		return capacity - reservedCount;
	}

	public boolean isAvailable() {
		return reservedCount < capacity;
	}

	public UUID getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public Instant getStartsAt() {
		return startsAt;
	}

	public String getLocation() {
		return location;
	}

	public int getCapacity() {
		return capacity;
	}

	public int getReservedCount() {
		return reservedCount;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
