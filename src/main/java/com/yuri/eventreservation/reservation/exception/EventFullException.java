package com.yuri.eventreservation.reservation.exception;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class EventFullException extends RuntimeException {

	public static final String CODE = "EVENT_FULL";

	public EventFullException(UUID eventId) {
		super("Event has no available spots: " + eventId);
	}
}
