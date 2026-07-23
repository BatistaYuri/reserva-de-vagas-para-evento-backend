package com.yuri.eventreservation.ratelimit;

import java.time.Duration;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("rate-limit")
public record RateLimitProperties(
		boolean enabled,
		boolean trustForwardedFor,
		@NotNull Duration window,
		@Min(1) int limit) {

	public RateLimitProperties {
		if (window == null || window.isZero() || window.isNegative()) {
			throw new IllegalArgumentException("rate-limit.window must be positive");
		}
	}
}
