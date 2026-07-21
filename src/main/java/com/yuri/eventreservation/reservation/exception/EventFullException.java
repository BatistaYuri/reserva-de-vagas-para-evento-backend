package com.yuri.eventreservation.reservation.exception;

import java.util.UUID;

public class EventFullException extends RuntimeException {

	public static final String CODE = "EVENT_FULL";

	public EventFullException(UUID eventId) {
		super("Event has no available spots: " + eventId);
	}
}
