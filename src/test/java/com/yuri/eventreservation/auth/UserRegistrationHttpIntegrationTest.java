package com.yuri.eventreservation.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
class UserRegistrationHttpIntegrationTest extends PostgreSQLIntegrationTest {

	private static final String PASSWORD = "secure-password-123";

	@LocalServerPort
	private int port;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private PasswordEncoder passwordEncoder;
	private final HttpClient httpClient = HttpClient.newHttpClient();

	@BeforeEach
	@AfterEach
	void deleteUsers() {
		userRepository.deleteAll();
	}

	@Test
	void registersNormalizedUserWithoutExposingCredentials(CapturedOutput output) throws Exception {
		HttpResponse<String> response = register("""
				{"name":"  Maria Silva  ","email":"  MARIA@EXAMPLE.COM  ","password":"%s"}
				""".formatted(PASSWORD));

		assertThat(response.statusCode()).isEqualTo(201);
		assertThat(response.body()).contains(
				"\"name\":\"Maria Silva\"",
				"\"email\":\"maria@example.com\"",
				"\"createdAt\":");
		assertThat(response.body()).doesNotContain("password", PASSWORD);

		var persisted = userRepository.findByEmail("maria@example.com").orElseThrow();
		assertThat(persisted.getPasswordHash()).isNotEqualTo(PASSWORD);
		assertThat(passwordEncoder.matches(PASSWORD, persisted.getPasswordHash())).isTrue();
		assertThat(response.body()).doesNotContain(persisted.getPasswordHash());
		assertThat(output.getAll()).doesNotContain(PASSWORD, persisted.getPasswordHash());
	}

	@Test
	void validatesRegistrationRequestWithoutLoggingPasswords(CapturedOutput output) throws Exception {
		assertThat(register("""
				{"name":" ","email":"invalid","password":"short"}
				""").statusCode()).isEqualTo(400);
		assertThat(register("""
				{"name":"Maria","email":"maria@example.com","password":"short"}
				""").statusCode()).isEqualTo(400);
		assertThat(register("""
				{"name":"Maria","email":"maria@example.com","password":"%s"}
				""".formatted("a".repeat(65))).statusCode()).isEqualTo(400);
		assertThat(userRepository.count()).isZero();
		assertThat(output.getAll()).doesNotContain("short", "a".repeat(65));
	}

	@Test
	void returnsConflictForNormalizedDuplicateWithoutPartialUser() throws Exception {
		assertThat(register(validBody("maria@example.com")).statusCode()).isEqualTo(201);
		assertThat(register(validBody("  MARIA@EXAMPLE.COM  ")).statusCode()).isEqualTo(409);
		assertThat(userRepository.count()).isEqualTo(1);
	}

	@Test
	void allowsOnlyOneConcurrentRegistrationForSameNormalizedEmail() throws Exception {
		int attemptCount = 6;
		var ready = new CountDownLatch(attemptCount);
		var start = new CountDownLatch(1);
		var executor = Executors.newFixedThreadPool(attemptCount);

		try {
			var futures = new ArrayList<java.util.concurrent.Future<Integer>>(attemptCount);
			for (int index = 0; index < attemptCount; index++) {
				int attempt = index;
				futures.add(executor.submit(() -> {
					ready.countDown();
					if (!start.await(10, TimeUnit.SECONDS)) {
						throw new IllegalStateException("Concurrent requests did not start in time");
					}
					String email = attempt % 2 == 0
							? "CONCURRENT@EXAMPLE.COM"
							: "  concurrent@example.com  ";
					return register(validBody(email)).statusCode();
				}));
			}

			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();

			var statuses = new ArrayList<Integer>(attemptCount);
			for (var future : futures) {
				statuses.add(future.get(20, TimeUnit.SECONDS));
			}

			assertThat(statuses).allMatch(status -> status == 201 || status == 409);
			assertThat(statuses).filteredOn(status -> status == 201).hasSize(1);
			assertThat(userRepository.count()).isEqualTo(1);
		}
		finally {
			start.countDown();
			executor.shutdownNow();
		}
	}

	private String validBody(String email) {
		return """
				{"name":"Maria Silva","email":"%s","password":"%s"}
				""".formatted(email, PASSWORD);
	}

	private HttpResponse<String> register(String body) throws IOException, InterruptedException {
		var request = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + "/api/v1/auth/register"))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body))
				.build();
		return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	}
}
