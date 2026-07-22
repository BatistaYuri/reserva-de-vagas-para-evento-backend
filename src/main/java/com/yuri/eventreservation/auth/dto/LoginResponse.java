package com.yuri.eventreservation.auth.dto;

public record LoginResponse(String accessToken, String tokenType, long expiresIn) {

	public static LoginResponse from(TokenResult result) {
		return new LoginResponse(result.accessToken(), "Bearer", result.expiresIn());
	}
}
