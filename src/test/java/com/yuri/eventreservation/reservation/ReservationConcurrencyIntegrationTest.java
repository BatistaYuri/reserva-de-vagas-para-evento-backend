package com.yuri.eventreservation.reservation;
import static org.assertj.core.api.Assertions.assertThat;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.auth.service.JwtService;
import com.yuri.eventreservation.notification.repository.NotificationRepository;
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
class ReservationConcurrencyIntegrationTest extends PostgreSQLIntegrationTest {

	private static final UUID CAPACITY_ONE_EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");
	private static final UUID CAPACITY_THREE_EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

	@LocalServerPort
	private int port;
	@Autowired
	private JdbcClient jdbcClient;
	@Autowired
	private NotificationRepository notificationRepository;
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
	void confirmsExactlyOneReservationForCapacityOne() throws Exception {
		var statuses = createConcurrently(
				CAPACITY_ONE_EVENT_ID,
				8,
				index -> "participant-" + index + "@example.com");

		assertExpectedResponses(statuses, 1);
		assertConsistentEventState(CAPACITY_ONE_EVENT_ID, 1);
	}

	@Test
	void confirmsExactlyThreeReservationsForCapacityThree() throws Exception {
		var statuses = createConcurrently(
				CAPACITY_THREE_EVENT_ID,
				12,
				index -> "participant-" + index + "@example.com");

		assertExpectedResponses(statuses, 3);
		assertConsistentEventState(CAPACITY_THREE_EVENT_ID, 3);
	}

	@Test
	void confirmsConcurrentParticipantAtMostOnce() throws Exception {
		var statuses = createConcurrently(
				CAPACITY_THREE_EVENT_ID,
				8,
				index -> "same-participant@example.com");

		assertExpectedResponses(statuses, 1);
		assertConsistentEventState(CAPACITY_THREE_EVENT_ID, 1);
		assertThat(userReservationCount(
				CAPACITY_THREE_EVENT_ID,
				userRepository.findByEmail("same-participant@example.com").orElseThrow().getId())).isEqualTo(1);
	}

	private List<Integer> createConcurrently(
			UUID eventId,
			int requestCount,
			IntFunction<String> emailForRequest) throws Exception {
		var ready = new CountDownLatch(requestCount);
		var start = new CountDownLatch(1);
		var executor = Executors.newFixedThreadPool(requestCount);
		var usersByEmail = new HashMap<String, UUID>();
		var userIds = new ArrayList<UUID>(requestCount);
		for (int index = 0; index < requestCount; index++) {
			String email = emailForRequest.apply(index);
			userIds.add(usersByEmail.computeIfAbsent(email, this::persistUser));
		}

		try {
			var futures = new ArrayList<java.util.concurrent.Future<Integer>>(requestCount);
			for (int index = 0; index < requestCount; index++) {
				int requestIndex = index;
				futures.add(executor.submit(() -> {
					ready.countDown();
					if (!start.await(10, TimeUnit.SECONDS)) {
						throw new IllegalStateException("Concurrent requests did not start in time");
					}
					return post(eventId, userIds.get(requestIndex)).statusCode();
				}));
			}

			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();

			var statuses = new ArrayList<Integer>(requestCount);
			for (var future : futures) {
				statuses.add(future.get(15, TimeUnit.SECONDS));
			}
			return statuses;
		}
		finally {
			start.countDown();
			executor.shutdownNow();
		}
	}

	private HttpResponse<String> post(UUID eventId, UUID userId) throws Exception {
		var request = HttpRequest.newBuilder()
				.uri(URI.create(baseUrl() + "/api/v1/events/" + eventId + "/reservations"))
				.header("Authorization", "Bearer " + jwtService.issue(userId).accessToken())
				.POST(HttpRequest.BodyPublishers.noBody())
				.build();
		return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private void assertExpectedResponses(List<Integer> statuses, int expectedCreated) {
		assertThat(statuses).allMatch(status -> status == 201 || status == 409);
		assertThat(statuses).doesNotContain(500);
		assertThat(statuses.stream().filter(status -> status == 201)).hasSize(expectedCreated);
	}

	private void assertConsistentEventState(UUID eventId, int expectedReservations) {
		assertThat(reservationCount(eventId)).isEqualTo(expectedReservations);
		assertThat(notificationRepository.count()).isEqualTo(expectedReservations);
		assertThat(reservedCount(eventId)).isEqualTo(expectedReservations);
		assertThat(reservedCount(eventId)).isLessThanOrEqualTo(capacity(eventId));
	}

	private int reservationCount(UUID eventId) {
		return jdbcClient.sql("SELECT COUNT(*) FROM reservations WHERE event_id = :eventId")
				.param("eventId", eventId)
				.query(Integer.class)
				.single();
	}

	private int userReservationCount(UUID eventId, UUID userId) {
		return jdbcClient.sql("""
				SELECT COUNT(*)
				FROM reservations
				WHERE event_id = :eventId AND user_id = :userId
				""")
				.param("eventId", eventId)
				.param("userId", userId)
				.query(Integer.class)
				.single();
	}

	private UUID persistUser(String email) {
		return userRepository.saveAndFlush(new User(
				"Concurrent Participant", email, "{noop}password", Instant.now())).getId();
	}

	private int reservedCount(UUID eventId) {
		return eventValue(eventId, "reserved_count");
	}

	private int capacity(UUID eventId) {
		return eventValue(eventId, "capacity");
	}

	private int eventValue(UUID eventId, String column) {
		return jdbcClient.sql("SELECT " + column + " FROM events WHERE id = :eventId")
				.param("eventId", eventId)
				.query(Integer.class)
				.single();
	}

	private String baseUrl() {
		return "http://localhost:" + port;
	}
}
