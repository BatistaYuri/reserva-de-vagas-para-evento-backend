package com.yuri.eventreservation.event;
import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EventCatalogHttpIntegrationTest extends PostgreSQLIntegrationTest {

	@LocalServerPort
	private int port;
	private static final String FIRST_EVENT_ID = "00000000-0000-0000-0000-000000000001";
	private final HttpClient httpClient = HttpClient.newHttpClient();
	@Autowired
	private JdbcClient jdbcClient;

	@BeforeEach
	void resetEventCapacity() {
		jdbcClient.sql("UPDATE events SET reserved_count = 0").update();
	}

	@Test
	void listsInitialEventsWithoutExposingInternalFields() throws Exception {
		var response = get("/api/v1/events");

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains(
				FIRST_EVENT_ID,
				"00000000-0000-0000-0000-000000000002",
				"00000000-0000-0000-0000-000000000003",
				"\"available\":true")
				.doesNotContain("capacity", "availableSpots", "reservedCount");
	}

	@Test
	void reportsUnavailableEventWithoutExposingCapacityNumbers() throws Exception {
		jdbcClient.sql("UPDATE events SET reserved_count = capacity WHERE id = :eventId")
				.param("eventId", UUID.fromString(FIRST_EVENT_ID))
				.update();

		var response = get("/api/v1/events");

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body())
				.contains("\"id\":\"" + FIRST_EVENT_ID + "\"", "\"available\":false")
				.doesNotContain("capacity", "availableSpots", "reservedCount");
	}

	@Test
	void getsEventDetailWithCurrentAvailability() throws Exception {
		var response = get("/api/v1/events/" + FIRST_EVENT_ID);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains(
				"\"id\":\"" + FIRST_EVENT_ID + "\"",
				"\"name\":\"Workshop de Arquitetura de Software\"",
				"\"startsAt\":\"2026-08-15T12:00:00Z\"",
				"\"location\":\"Online\"",
				"\"capacity\":3",
				"\"availableSpots\":3")
				.doesNotContain("reservedCount");
	}

	@Test
	void returnsNotFoundForUnknownEvent() throws Exception {
		var response = get("/api/v1/events/00000000-0000-0000-0000-000000000099");
		assertThat(response.statusCode()).isEqualTo(404);
	}

	@Test
	void returnsBadRequestForMalformedEventId() throws Exception {
		var response = get("/api/v1/events/not-a-uuid");
		assertThat(response.statusCode()).isEqualTo(400);
	}

	private HttpResponse<String> get(String path) throws IOException, InterruptedException {
		var request = HttpRequest.newBuilder().uri(URI.create("http://localhost:" + port + path)).GET().build();
		return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	}

}
