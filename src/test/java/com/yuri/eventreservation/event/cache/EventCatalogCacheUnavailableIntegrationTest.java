package com.yuri.eventreservation.event.cache;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.Instant;
import java.util.UUID;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.event.service.EventService;
import com.yuri.eventreservation.reservation.dto.CreateReservationCommand;
import com.yuri.eventreservation.reservation.service.ReservationService;
import com.yuri.eventreservation.user.model.User;
import com.yuri.eventreservation.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest(properties = {
		"spring.data.redis.host=127.0.0.1",
		"spring.data.redis.port=1",
		"spring.data.redis.connect-timeout=100ms",
		"spring.data.redis.timeout=100ms"
})
class EventCatalogCacheUnavailableIntegrationTest extends PostgreSQLIntegrationTest {
	private static final UUID CAPACITY_ONE_EVENT_ID =
			UUID.fromString("00000000-0000-0000-0000-000000000003");

	@Autowired
	private EventService eventService;
	@Autowired
	private ReservationService reservationService;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private JdbcClient jdbcClient;

	@BeforeEach
	@AfterEach
	void resetState() {
		jdbcClient.sql("DELETE FROM notifications").update();
		jdbcClient.sql("DELETE FROM reservations").update();
		jdbcClient.sql("DELETE FROM users").update();
		jdbcClient.sql("UPDATE events SET reserved_count = 0").update();
	}

	@Test
	void fallsBackToPostgreSqlWhenRedisIsUnavailable() {
		assertThat(eventService.listEvents())
				.hasSize(3)
				.extracting(event -> event.id())
				.doesNotContainNull();
	}

	@Test
	void keepsReservationSuccessfulWhenPostCommitEvictionFails() {
		User user = userRepository.saveAndFlush(new User(
				"Cache Participant", "redis-down@example.com", "{noop}password", Instant.now()));

		var result = reservationService.create(
				new CreateReservationCommand(CAPACITY_ONE_EVENT_ID, user.getId()));

		assertThat(result.id()).isNotNull();
		assertThat(jdbcClient.sql("SELECT reserved_count FROM events WHERE id = :eventId")
				.param("eventId", CAPACITY_ONE_EVENT_ID)
				.query(Integer.class)
				.single()).isEqualTo(1);
		assertThat(jdbcClient.sql("SELECT COUNT(*) FROM reservations")
				.query(Integer.class).single()).isEqualTo(1);
		assertThat(jdbcClient.sql("SELECT COUNT(*) FROM notifications")
				.query(Integer.class).single()).isEqualTo(1);
	}
}
