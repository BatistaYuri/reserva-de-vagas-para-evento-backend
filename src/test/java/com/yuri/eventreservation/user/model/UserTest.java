package com.yuri.eventreservation.user.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class UserTest {

	@Test
	void createsUserAndNormalizesIdentityData() {
		Instant createdAt = Instant.parse("2026-07-22T12:00:00Z");

		User user = new User(
				"  Maria Silva  ",
				"  MARIA.SILVA@Example.COM  ",
				"encoded-password",
				createdAt
		);

		assertThat(user.getId()).isNotNull();
		assertThat(user.getName()).isEqualTo("Maria Silva");
		assertThat(user.getEmail()).isEqualTo("maria.silva@example.com");
		assertThat(user.getPasswordHash()).isEqualTo("encoded-password");
		assertThat(user.getCreatedAt()).isEqualTo(createdAt);
	}
}
