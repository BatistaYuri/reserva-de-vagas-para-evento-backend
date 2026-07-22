package com.yuri.eventreservation.auth.dto;

import java.time.Instant;
import java.util.UUID;

import com.yuri.eventreservation.user.model.User;

public record UserResult(UUID id, String name, String email, Instant createdAt) {

	public static UserResult from(User user) {
		return new UserResult(user.getId(), user.getName(), user.getEmail(), user.getCreatedAt());
	}
}
