package com.yuri.eventreservation.reservation.dto;

import java.time.Instant;
import java.util.UUID;

import com.yuri.eventreservation.reservation.model.ReservationStatus;

public record ReservationResponse(
		UUID id,
		UUID eventId,
		ReservationStatus status,
		Instant createdAt) {

	public static ReservationResponse from(ReservationResult result) {
		return new ReservationResponse(
				result.id(),
				result.eventId(),
				result.status(),
				result.createdAt());
	}
}
