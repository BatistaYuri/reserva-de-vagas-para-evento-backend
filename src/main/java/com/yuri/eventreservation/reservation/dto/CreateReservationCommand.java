package com.yuri.eventreservation.reservation.dto;
import java.util.UUID;

public record CreateReservationCommand(
		UUID eventId,
		String participantName,
		String participantEmail) {
}
