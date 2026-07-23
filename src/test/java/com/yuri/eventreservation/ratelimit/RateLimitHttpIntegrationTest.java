package com.yuri.eventreservation.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import com.yuri.eventreservation.auth.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(
		webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = {
				"rate-limit.trust-forwarded-for=true",
				"rate-limit.window=30s",
				"rate-limit.limit=2"
		})
class RateLimitHttpIntegrationTest {

	private static final String UNKNOWN_EVENT_ID = "00000000-0000-0000-0000-000000000099";
	private static final GenericContainer<?> REDIS =
			new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
					.withExposedPorts(6379);
	private static final PostgreSQLContainer POSTGRESQL =
			new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"));

	static {
		POSTGRESQL.start();
		REDIS.start();
	}

	@DynamicPropertySource
	static void configureRedis(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", POSTGRESQL::getJdbcUrl);
		registry.add("spring.datasource.username", POSTGRESQL::getUsername);
		registry.add("spring.datasource.password", POSTGRESQL::getPassword);
		registry.add("spring.data.redis.host", REDIS::getHost);
		registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
		registry.add("spring.datasource.hikari.maximum-pool-size", () -> 2);
		registry.add("rate-limit.enabled", () -> true);
		registry.add("notification.publisher-interval", () -> 3600000);
		registry.add("spring.rabbitmq.listener.simple.auto-startup", () -> false);
		registry.add("auth.jwt.issuer", () -> "https://event-reservation-api.test");
		registry.add("auth.jwt.secret",
				() -> "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=");
		registry.add("auth.jwt.access-token-ttl", () -> "PT8H");
	}

	@LocalServerPort
	private int port;
	@Autowired
	private StringRedisTemplate redisTemplate;
	@Autowired
	private JwtService jwtService;
	private final HttpClient httpClient = HttpClient.newHttpClient();

	@BeforeEach
	void clearRateLimits() {
		redisTemplate.getConnectionFactory().getConnection().serverCommands().flushDb();
	}

	@Test
	void sharesOneLimitAcrossPublicRoutesAndReturnsRetryAfter() throws Exception {
		assertThat(getHealth("203.0.113.10").statusCode()).isEqualTo(200);
		assertThat(getHealth("203.0.113.10").statusCode()).isEqualTo(200);

		HttpResponse<String> rejected = login("203.0.113.10");

		assertThat(rejected.statusCode()).isEqualTo(429);
		assertThat(rejected.headers().firstValue("Retry-After")).isPresent()
				.get().asString().matches("\\d+");
	}

	@Test
	void keepsPublicRequestCountersIndependentByClientIp() throws Exception {
		assertThat(getHealth("203.0.113.20").statusCode()).isEqualTo(200);
		assertThat(getHealth("203.0.113.20").statusCode()).isEqualTo(200);
		assertThat(getHealth("203.0.113.20").statusCode()).isEqualTo(429);

		assertThat(getHealth("203.0.113.21").statusCode()).isEqualTo(200);
	}

	@Test
	void limitsReservationAttemptsByAuthenticatedUser() throws Exception {
		String firstToken = jwtService.issue(UUID.randomUUID()).accessToken();
		String secondToken = jwtService.issue(UUID.randomUUID()).accessToken();

		assertThat(reserve(firstToken).statusCode()).isEqualTo(404);
		assertThat(reserve(firstToken).statusCode()).isEqualTo(404);
		assertThat(reserve(firstToken).statusCode()).isEqualTo(429);

		assertThat(reserve(secondToken).statusCode()).isEqualTo(404);
	}

	private HttpResponse<String> login(String forwardedFor)
			throws IOException, InterruptedException {
		return send(HttpRequest.newBuilder()
				.uri(URI.create(baseUrl() + "/api/v1/auth/login"))
				.header("Content-Type", "application/json")
				.header("X-Forwarded-For", forwardedFor)
				.POST(HttpRequest.BodyPublishers.ofString(
						"{\"email\":\"missing@example.com\",\"password\":\"invalid-password\"}"))
				.build());
	}

	private HttpResponse<String> getHealth(String forwardedFor)
			throws IOException, InterruptedException {
		return send(HttpRequest.newBuilder()
				.uri(URI.create(baseUrl() + "/api/v1/health"))
				.header("X-Forwarded-For", forwardedFor)
				.GET()
				.build());
	}

	private HttpResponse<String> reserve(String token)
			throws IOException, InterruptedException {
		return send(HttpRequest.newBuilder()
				.uri(URI.create(baseUrl() + "/api/v1/events/" + UNKNOWN_EVENT_ID + "/reservations"))
				.header("Authorization", "Bearer " + token)
				.POST(HttpRequest.BodyPublishers.noBody())
				.build());
	}

	private HttpResponse<String> send(HttpRequest request)
			throws IOException, InterruptedException {
		return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private String baseUrl() {
		return "http://localhost:" + port;
	}
}
