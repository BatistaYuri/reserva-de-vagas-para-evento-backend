package com.yuri.eventreservation.event.exception;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class EventNotFoundException extends RuntimeException {
	public EventNotFoundException(UUID eventId) {
		super("Event not found: " + eventId);
	}
}
