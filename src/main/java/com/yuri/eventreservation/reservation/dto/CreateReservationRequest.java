package com.yuri.eventreservation.reservation.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateReservationRequest(
		@NotBlank @Size(max = 150) String participantName,
		@NotBlank @Email @Size(max = 320) String participantEmail) {

	public CreateReservationRequest {
		participantName = trim(participantName);
		participantEmail = trim(participantEmail);
	}

	private static String trim(String value) {
		return value == null ? null : value.trim();
	}
}
