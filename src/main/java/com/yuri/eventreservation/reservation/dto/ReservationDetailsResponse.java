package com.yuri.eventreservation.reservation.dto;

import java.time.Instant;
import java.util.UUID;

import com.yuri.eventreservation.reservation.model.ReservationStatus;

public record ReservationDetailsResponse(
		UUID id,
		UUID eventId,
		String eventName,
		Instant startsAt,
		String location,
		ReservationStatus status,
		Instant createdAt) {

	public static ReservationDetailsResponse from(ReservationDetailsResult result) {
		return new ReservationDetailsResponse(
				result.id(),
				result.eventId(),
				result.eventName(),
				result.startsAt(),
				result.location(),
				result.status(),
				result.createdAt());
	}
}
