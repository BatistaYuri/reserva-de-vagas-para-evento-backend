package com.yuri.eventreservation.reservation;
import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.regex.Pattern;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.auth.service.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReservationHttpIntegrationTest extends PostgreSQLIntegrationTest {

	private static final String AVAILABLE_EVENT_ID = "00000000-0000-0000-0000-000000000001";
	private static final String FULL_EVENT_ID = "00000000-0000-0000-0000-000000000003";
	private static final String UNKNOWN_ID = "00000000-0000-0000-0000-000000000099";
	private static final Pattern RESERVATION_ID_PATTERN = Pattern.compile("\\\"id\\\":\\\"([^\\\"]+)\\\"");

	@LocalServerPort
	private int port;
	@Autowired
	private JdbcClient jdbcClient;
	@Autowired
	private JwtService jwtService;
	private final HttpClient httpClient = HttpClient.newHttpClient();

	@BeforeEach
	@AfterEach
	void resetReservationsAndCapacity() {
		jdbcClient.sql("DELETE FROM notifications").update();
		jdbcClient.sql("DELETE FROM reservations").update();
		jdbcClient.sql("UPDATE events SET reserved_count = 0").update();
	}

	@Test
	void createsAndGetsReservation() throws Exception {
		var created = post(AVAILABLE_EVENT_ID, """
				{"participantName":"  Maria Silva  ","participantEmail":"  MARIA@EXAMPLE.COM  "}
				""");

		assertThat(created.statusCode()).isEqualTo(201);
		assertThat(created.headers().firstValue("Location")).isEmpty();
		assertThat(created.body()).contains(
				"\"eventId\":\"" + AVAILABLE_EVENT_ID + "\"",
				"\"participantName\":\"Maria Silva\"",
				"\"participantEmail\":\"maria@example.com\"",
				"\"status\":\"CONFIRMED\"",
				"\"createdAt\":");

		String reservationId = reservationIdFrom(created.body());
		var found = get("/api/v1/reservations/" + reservationId);
		assertThat(found.statusCode()).isEqualTo(200);
		assertThat(found.body()).contains(
				"\"id\":\"" + reservationId + "\"",
				"\"eventId\":\"" + AVAILABLE_EVENT_ID + "\"",
				"\"participantName\":\"Maria Silva\"",
				"\"participantEmail\":\"maria@example.com\"",
				"\"status\":\"CONFIRMED\"");
	}

	@Test
	void validatesRequestAndIdentifiers() throws Exception {
		assertThat(post(AVAILABLE_EVENT_ID, """
				{"participantName":" ","participantEmail":"invalid-email"}
				""").statusCode()).isEqualTo(400);
		assertThat(post(AVAILABLE_EVENT_ID, """
				{"participantName":"Maria Silva","participantEmail":""}
				""").statusCode()).isEqualTo(400);
		assertThat(post(AVAILABLE_EVENT_ID,
				"{\"participantName\":\"" + "a".repeat(151)
						+ "\",\"participantEmail\":\"maria@example.com\"}").statusCode()).isEqualTo(400);
		assertThat(post(AVAILABLE_EVENT_ID,
				"{\"participantName\":\"Maria Silva\",\"participantEmail\":\""
						+ "a".repeat(309) + "@example.com\"}").statusCode()).isEqualTo(400);
		assertThat(post("not-a-uuid", validBody()).statusCode()).isEqualTo(400);
		assertThat(get("/api/v1/reservations/not-a-uuid").statusCode()).isEqualTo(400);
	}

	@Test
	void returnsNotFoundForUnknownEventAndReservation() throws Exception {
		assertThat(post(UNKNOWN_ID, validBody()).statusCode()).isEqualTo(404);
		assertThat(get("/api/v1/reservations/" + UNKNOWN_ID).statusCode()).isEqualTo(404);
	}

	@Test
	void returnsConflictForFullEventAndDuplicateParticipant() throws Exception {
		jdbcClient.sql("UPDATE events SET reserved_count = capacity WHERE id = :eventId")
				.param("eventId", UUID.fromString(FULL_EVENT_ID))
				.update();

		assertThat(post(FULL_EVENT_ID, validBody()).statusCode()).isEqualTo(409);
		assertThat(post(AVAILABLE_EVENT_ID, validBody()).statusCode()).isEqualTo(201);
		assertThat(post(AVAILABLE_EVENT_ID, """
				{"participantName":"Outra Maria","participantEmail":"  MARIA@EXAMPLE.COM "}
				""").statusCode()).isEqualTo(409);
	}

	private String validBody() {
		return """
				{"participantName":"Maria Silva","participantEmail":"maria@example.com"}
				""";
	}

	private HttpResponse<String> post(String eventId, String body) throws IOException, InterruptedException {
		var request = HttpRequest.newBuilder()
				.uri(URI.create(baseUrl() + "/api/v1/events/" + eventId + "/reservations"))
				.header("Content-Type", "application/json")
				.header("Authorization", bearerToken())
				.POST(HttpRequest.BodyPublishers.ofString(body))
				.build();
		return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> get(String path) throws IOException, InterruptedException {
		return get(URI.create(baseUrl() + path));
	}

	private HttpResponse<String> get(URI uri) throws IOException, InterruptedException {
		var request = HttpRequest.newBuilder()
				.uri(uri)
				.header("Authorization", bearerToken())
				.GET()
				.build();
		return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private String baseUrl() {
		return "http://localhost:" + port;
	}

	private String bearerToken() {
		return "Bearer " + jwtService.issue(UUID.randomUUID()).accessToken();
	}

	private String reservationIdFrom(String responseBody) {
		var matcher = RESERVATION_ID_PATTERN.matcher(responseBody);
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}
}
