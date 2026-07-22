package com.yuri.eventreservation.auth.dto;

public record TokenResult(String accessToken, long expiresIn) {
}
