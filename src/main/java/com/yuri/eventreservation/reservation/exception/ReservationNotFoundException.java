package com.yuri.eventreservation.reservation.exception;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class ReservationNotFoundException extends RuntimeException {

	public ReservationNotFoundException(UUID reservationId) {
		super("Reservation not found: " + reservationId);
	}
}
