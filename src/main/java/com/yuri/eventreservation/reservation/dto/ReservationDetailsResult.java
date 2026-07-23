package com.yuri.eventreservation.reservation.dto;

import java.time.Instant;
import java.util.UUID;

import com.yuri.eventreservation.reservation.model.ReservationStatus;

public record ReservationDetailsResult(
		UUID id,
		UUID eventId,
		String eventName,
		Instant startsAt,
		String location,
		ReservationStatus status,
		Instant createdAt) {
}
