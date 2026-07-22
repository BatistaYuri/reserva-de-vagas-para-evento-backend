package com.yuri.eventreservation.reservation.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class UserAlreadyReservedException extends RuntimeException {

	public static final String CODE = "USER_ALREADY_RESERVED";

	public UserAlreadyReservedException(UUID eventId) {
		super("User already has a reservation for event: " + eventId);
	}
}
