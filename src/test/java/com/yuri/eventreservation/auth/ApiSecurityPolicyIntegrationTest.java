package com.yuri.eventreservation.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import com.yuri.eventreservation.auth.service.JwtService;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiSecurityPolicyIntegrationTest extends PostgreSQLIntegrationTest {

	private static final String UNKNOWN_ID = "00000000-0000-0000-0000-000000000099";

	@LocalServerPort
	private int port;
	@Autowired
	private JwtService jwtService;
	@Autowired
	private UserRepository userRepository;
	private final HttpClient httpClient = HttpClient.newHttpClient();

	@BeforeEach
	@AfterEach
	void deleteUsers() {
		userRepository.deleteAll();
	}

	@Test
	void exposesHealthAndEventCatalogWithoutToken() throws Exception {
		assertThat(get("/api/v1/health", null).statusCode()).isEqualTo(200);
		assertThat(get("/api/v1/events", null).statusCode()).isEqualTo(200);
		assertThat(get("/api/v1/events/00000000-0000-0000-0000-000000000001", null).statusCode())
				.isEqualTo(200);
	}

	@Test
	void exposesRegistrationAndLoginWithoutBearerToken() throws Exception {
		assertThat(post("/api/v1/auth/register", """
				{"name":"Maria Silva","email":"maria@example.com","password":"secure-password-123"}
				""", null).statusCode()).isEqualTo(201);
		assertThat(post("/api/v1/auth/login", """
				{"email":"maria@example.com","password":"secure-password-123"}
				""", null).statusCode()).isEqualTo(200);
	}

	@Test
	void rejectsProtectedReservationRoutesWithoutToken() throws Exception {
		assertThat(post("/api/v1/events/" + UNKNOWN_ID + "/reservations", reservationBody(), null).statusCode())
				.isEqualTo(401);
		assertThat(get("/api/v1/reservations/" + UNKNOWN_ID, null).statusCode()).isEqualTo(401);
	}

	@Test
	void rejectsProtectedReservationRoutesWithInvalidToken() throws Exception {
		String token = jwtService.issue(UUID.randomUUID()).accessToken();
		String[] tokenParts = token.split("\\.");
		String signature = tokenParts[2];
		String invalidToken = tokenParts[0] + "." + tokenParts[1] + "."
				+ (signature.startsWith("a") ? "b" : "a") + signature.substring(1);

		assertThat(post("/api/v1/events/" + UNKNOWN_ID + "/reservations",
				reservationBody(), invalidToken).statusCode()).isEqualTo(401);
		assertThat(get("/api/v1/reservations/" + UNKNOWN_ID, invalidToken).statusCode()).isEqualTo(401);
	}

	@Test
	void allowsValidTokenToReachReservationBusinessHandling() throws Exception {
		String token = jwtService.issue(UUID.randomUUID()).accessToken();

		assertThat(post("/api/v1/events/" + UNKNOWN_ID + "/reservations",
				reservationBody(), token).statusCode()).isEqualTo(404);
		assertThat(get("/api/v1/reservations/" + UNKNOWN_ID, token).statusCode()).isEqualTo(404);
	}

	private String reservationBody() {
		return """
				{"participantName":"Maria Silva","participantEmail":"maria@example.com"}
				""";
	}

	private HttpResponse<String> get(String path, String token) throws IOException, InterruptedException {
		var builder = HttpRequest.newBuilder().uri(URI.create(baseUrl() + path)).GET();
		if (token != null) {
			builder.header("Authorization", "Bearer " + token);
		}
		return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> post(String path, String body, String token)
			throws IOException, InterruptedException {
		var builder = HttpRequest.newBuilder()
				.uri(URI.create(baseUrl() + path))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body));
		if (token != null) {
			builder.header("Authorization", "Bearer " + token);
		}
		return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
	}

	private String baseUrl() {
		return "http://localhost:" + port;
	}
}
