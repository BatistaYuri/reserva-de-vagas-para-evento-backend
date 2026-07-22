package com.yuri.eventreservation.auth.config;

import java.time.Duration;
import java.net.URI;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("auth.jwt")
public record JwtProperties(
		@NotBlank String issuer,
		@NotBlank String secret,
		@NotNull Duration accessTokenTtl) {

	public JwtProperties {
		if (issuer != null && !issuer.isBlank() && !URI.create(issuer).isAbsolute()) {
			throw new IllegalArgumentException("auth.jwt.issuer must be an absolute URI");
		}
		if (accessTokenTtl != null && (accessTokenTtl.isZero() || accessTokenTtl.isNegative())) {
			throw new IllegalArgumentException("auth.jwt.access-token-ttl must be positive");
		}
	}
}
