package com.yuri.eventreservation.reservation;
import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.auth.service.JwtService;
import com.yuri.eventreservation.user.model.User;
import com.yuri.eventreservation.user.repository.UserRepository;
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
	@Autowired
	private UserRepository userRepository;
	private final HttpClient httpClient = HttpClient.newHttpClient();

	@BeforeEach
	@AfterEach
	void resetReservationsAndCapacity() {
		jdbcClient.sql("DELETE FROM notifications").update();
		jdbcClient.sql("DELETE FROM reservations").update();
		jdbcClient.sql("DELETE FROM users").update();
		jdbcClient.sql("UPDATE events SET reserved_count = 0").update();
	}

	@Test
	void createsAndGetsReservation() throws Exception {
		User user = persistUser("Maria Silva", "maria@example.com");
		var created = post(AVAILABLE_EVENT_ID, user.getId());

		assertThat(created.statusCode()).isEqualTo(201);
		assertThat(created.headers().firstValue("Location")).isEmpty();
		assertThat(created.body()).contains(
				"\"eventId\":\"" + AVAILABLE_EVENT_ID + "\"",
				"\"status\":\"CONFIRMED\"",
				"\"createdAt\":")
				.doesNotContain("participantName", "participantEmail", "userId");

		String reservationId = reservationIdFrom(created.body());
		var found = get("/api/v1/reservations/" + reservationId, user.getId());
		assertThat(found.statusCode()).isEqualTo(200);
		assertThat(found.body()).contains(
				"\"id\":\"" + reservationId + "\"",
				"\"eventId\":\"" + AVAILABLE_EVENT_ID + "\"",
				"\"eventName\":\"Workshop de Arquitetura de Software\"",
				"\"startsAt\":\"2026-08-15T12:00:00Z\"",
				"\"location\":\"Online\"",
				"\"status\":\"CONFIRMED\"")
				.doesNotContain("participantName", "participantEmail", "userId");
	}

	@Test
	void validatesIdentifiers() throws Exception {
		User user = persistUser("Maria Silva", "maria@example.com");
		assertThat(post("not-a-uuid", user.getId()).statusCode()).isEqualTo(400);
		assertThat(get("/api/v1/reservations/not-a-uuid", user.getId()).statusCode()).isEqualTo(400);
	}

	@Test
	void returnsNotFoundForUnknownEventAndReservation() throws Exception {
		User user = persistUser("Maria Silva", "maria@example.com");
		assertThat(post(UNKNOWN_ID, user.getId()).statusCode()).isEqualTo(404);
		assertThat(get("/api/v1/reservations/" + UNKNOWN_ID, user.getId()).statusCode()).isEqualTo(404);
	}

	@Test
	void returnsConflictForFullEventAndDuplicateParticipant() throws Exception {
		User user = persistUser("Maria Silva", "maria@example.com");
		jdbcClient.sql("UPDATE events SET reserved_count = capacity WHERE id = :eventId")
				.param("eventId", UUID.fromString(FULL_EVENT_ID))
				.update();

		assertThat(post(FULL_EVENT_ID, user.getId()).statusCode()).isEqualTo(409);
		assertThat(post(AVAILABLE_EVENT_ID, user.getId()).statusCode()).isEqualTo(201);
		assertThat(post(AVAILABLE_EVENT_ID, user.getId()).statusCode()).isEqualTo(409);
	}

	@Test
	void hidesReservationFromAnotherUser() throws Exception {
		User owner = persistUser("Maria Silva", "maria@example.com");
		User stranger = persistUser("Joao Silva", "joao@example.com");
		String reservationId = reservationIdFrom(post(AVAILABLE_EVENT_ID, owner.getId()).body());

		assertThat(get("/api/v1/reservations/" + reservationId, stranger.getId()).statusCode()).isEqualTo(404);
	}

	@Test
	void listsOnlyAuthenticatedUserReservationsNewestFirst() throws Exception {
		User owner = persistUser("Maria Silva", "maria@example.com");
		User anotherUser = persistUser("Joao Silva", "joao@example.com");
		String firstReservationId = reservationIdFrom(post(AVAILABLE_EVENT_ID, owner.getId()).body());
		String secondReservationId = reservationIdFrom(post(FULL_EVENT_ID, owner.getId()).body());
		post(AVAILABLE_EVENT_ID, anotherUser.getId());

		var response = get("/api/v1/reservations", owner.getId());

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body())
				.contains(
						firstReservationId,
						secondReservationId,
						"\"eventName\":\"Workshop de Arquitetura de Software\"",
						"\"eventName\":\"Imersão em Sistemas Distribuídos\"",
						"\"startsAt\":\"2026-08-15T12:00:00Z\"",
						"\"startsAt\":\"2026-09-05T12:00:00Z\"",
						"\"location\":\"Online\"",
						"\"location\":\"Florianópolis/SC\"")
				.doesNotContain("participantName", "participantEmail", "userId");
		assertThat(response.body().indexOf(secondReservationId))
				.isLessThan(response.body().indexOf(firstReservationId));
	}

	@Test
	void returnsEmptyListWhenAuthenticatedUserHasNoReservations() throws Exception {
		User user = persistUser("Maria Silva", "maria@example.com");

		var response = get("/api/v1/reservations", user.getId());

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("[]");
	}

	@Test
	void derivesReservationOwnerFromTokenAndIgnoresParticipantBody() throws Exception {
		User owner = persistUser("Maria Silva", "maria@example.com");
		User attemptedOwner = persistUser("Fake User", "fake@example.com");
		String body = """
				{"userId":"%s","participantName":"Fake User","participantEmail":"fake@example.com"}
				""".formatted(attemptedOwner.getId());

		HttpResponse<String> response = postWithBody(AVAILABLE_EVENT_ID, owner.getId(), body);

		assertThat(response.statusCode()).isEqualTo(201);
		UUID persistedUserId = jdbcClient.sql("SELECT user_id FROM reservations")
				.query(UUID.class)
				.single();
		assertThat(persistedUserId).isEqualTo(owner.getId());
	}

	private HttpResponse<String> post(String eventId, UUID userId) throws IOException, InterruptedException {
		var request = HttpRequest.newBuilder()
				.uri(URI.create(baseUrl() + "/api/v1/events/" + eventId + "/reservations"))
				.header("Authorization", bearerToken(userId))
				.POST(HttpRequest.BodyPublishers.noBody())
				.build();
		return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> get(String path, UUID userId) throws IOException, InterruptedException {
		return get(URI.create(baseUrl() + path), userId);
	}

	private HttpResponse<String> postWithBody(String eventId, UUID userId, String body)
			throws IOException, InterruptedException {
		var request = HttpRequest.newBuilder()
				.uri(URI.create(baseUrl() + "/api/v1/events/" + eventId + "/reservations"))
				.header("Authorization", bearerToken(userId))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body))
				.build();
		return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> get(URI uri, UUID userId) throws IOException, InterruptedException {
		var request = HttpRequest.newBuilder()
				.uri(uri)
				.header("Authorization", bearerToken(userId))
				.GET()
				.build();
		return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private String baseUrl() {
		return "http://localhost:" + port;
	}

	private String bearerToken(UUID userId) {
		return "Bearer " + jwtService.issue(userId).accessToken();
	}

	private User persistUser(String name, String email) {
		return userRepository.saveAndFlush(new User(name, email, "{noop}password", Instant.now()));
	}

	private String reservationIdFrom(String responseBody) {
		var matcher = RESERVATION_ID_PATTERN.matcher(responseBody);
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}
}
