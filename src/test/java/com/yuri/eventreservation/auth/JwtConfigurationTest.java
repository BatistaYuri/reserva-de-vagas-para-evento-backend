package com.yuri.eventreservation.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.yuri.eventreservation.auth.config.JwtConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class JwtConfigurationTest {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
			.withUserConfiguration(JwtConfiguration.class);

	@Test
	void failsWithoutRequiredConfiguration() {
		contextRunner.run(context -> assertThat(context).hasFailed());
	}

	@Test
	void failsForInvalidSecret() {
		contextRunner
				.withPropertyValues(
						"auth.jwt.issuer=https://test-issuer.example",
						"auth.jwt.secret=not-base64!",
						"auth.jwt.access-token-ttl=PT15M")
				.run(context -> assertThat(context).hasFailed());
	}

	@Test
	void failsForShortSecret() {
		contextRunner
				.withPropertyValues(
						"auth.jwt.issuer=https://test-issuer.example",
						"auth.jwt.secret=c2hvcnQ=",
						"auth.jwt.access-token-ttl=PT15M")
				.run(context -> assertThat(context).hasFailed());
	}

	@Test
	void failsForNonPositiveTtl() {
		contextRunner
				.withPropertyValues(
						"auth.jwt.issuer=https://test-issuer.example",
						"auth.jwt.secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
						"auth.jwt.access-token-ttl=PT0S")
				.run(context -> assertThat(context).hasFailed());
	}
}
