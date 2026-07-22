package com.yuri.eventreservation.auth.dto;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id, String name, String email, Instant createdAt) {

	public static UserResponse from(UserResult result) {
		return new UserResponse(result.id(), result.name(), result.email(), result.createdAt());
	}
}
