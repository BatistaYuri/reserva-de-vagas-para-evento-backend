package com.yuri.eventreservation.reservation.exception;

import java.util.UUID;

public class ParticipantAlreadyReservedException extends RuntimeException {

	public static final String CODE = "PARTICIPANT_ALREADY_RESERVED";

	public ParticipantAlreadyReservedException(UUID eventId) {
		super("Participant already has a reservation for event: " + eventId);
	}
}
