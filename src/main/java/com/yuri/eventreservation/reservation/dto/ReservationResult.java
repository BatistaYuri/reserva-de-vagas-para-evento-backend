package com.yuri.eventreservation.reservation.dto;
import java.time.Instant;
import java.util.UUID;
import com.yuri.eventreservation.reservation.model.Reservation;
import com.yuri.eventreservation.reservation.model.ReservationStatus;

public record ReservationResult(
		UUID id,
		UUID eventId,
		String participantName,
		String participantEmail,
		ReservationStatus status,
		Instant createdAt) {

	public static ReservationResult from(Reservation reservation) {
		return new ReservationResult(
				reservation.getId(),
				reservation.getEventId(),
				reservation.getParticipantName(),
				reservation.getParticipantEmail(),
				reservation.getStatus(),
				reservation.getCreatedAt()
		);
	}
}
