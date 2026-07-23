package com.yuri.eventreservation.database;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

public abstract class PostgreSQLIntegrationTest {
	private static final PostgreSQLContainer POSTGRESQL = new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"));
	static {
		POSTGRESQL.start();
	}

	@DynamicPropertySource
	static void configurePostgreSQL(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", POSTGRESQL::getJdbcUrl);
		registry.add("spring.datasource.username", POSTGRESQL::getUsername);
		registry.add("spring.datasource.password", POSTGRESQL::getPassword);
		registry.add("notification.publisher-interval", () -> 3600000);
		registry.add("spring.rabbitmq.listener.simple.auto-startup", () -> false);
		registry.add("auth.jwt.issuer", () -> "https://event-reservation-api.test");
		registry.add("auth.jwt.secret", () -> "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=");
		registry.add("auth.jwt.access-token-ttl", () -> "PT8H");
		registry.add("rate-limit.enabled", () -> false);
	}
}
