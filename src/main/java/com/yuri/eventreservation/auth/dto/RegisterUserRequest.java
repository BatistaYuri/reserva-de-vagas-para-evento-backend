package com.yuri.eventreservation.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterUserRequest(
		@NotBlank @Size(max = 150) String name,
		@NotBlank @Email @Size(max = 320) String email,
		@NotBlank @Size(min = 8, max = 64) String password) {

	public RegisterUserRequest {
		name = trim(name);
		email = trim(email);
	}

	private static String trim(String value) {
		return value == null ? null : value.trim();
	}
}
