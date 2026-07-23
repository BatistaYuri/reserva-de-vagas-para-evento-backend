package com.yuri.eventreservation.reservation;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.Instant;
import java.util.UUID;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.event.exception.EventNotFoundException;
import com.yuri.eventreservation.notification.repository.NotificationRepository;
import com.yuri.eventreservation.reservation.dto.CreateReservationCommand;
import com.yuri.eventreservation.reservation.dto.ReservationDetailsResult;
import com.yuri.eventreservation.reservation.dto.ReservationResult;
import com.yuri.eventreservation.reservation.exception.EventFullException;
import com.yuri.eventreservation.reservation.exception.UserAlreadyReservedException;
import com.yuri.eventreservation.reservation.model.ReservationStatus;
import com.yuri.eventreservation.reservation.service.ReservationService;
import com.yuri.eventreservation.user.model.User;
import com.yuri.eventreservation.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
class ReservationServiceIntegrationTest extends PostgreSQLIntegrationTest {

	private static final UUID AVAILABLE_EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final UUID FULL_EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");

	@Autowired
	private ReservationService reservationService;
	@Autowired
	private NotificationRepository notificationRepository;
	@Autowired
	private JdbcClient jdbcClient;
	@Autowired
	private UserRepository userRepository;

	@BeforeEach
	@AfterEach
	void resetReservationsAndCapacity() {
		jdbcClient.sql("DELETE FROM notifications").update();
		jdbcClient.sql("DELETE FROM reservations").update();
		jdbcClient.sql("DELETE FROM users").update();
		jdbcClient.sql("UPDATE events SET reserved_count = 0").update();
	}

	@Test
	void createsReservationAndIncrementsCapacityAtomically() {
		User user = persistUser("Maria Silva", "maria@example.com");
		ReservationResult result = reservationService.create(command(AVAILABLE_EVENT_ID, user.getId()));

		assertThat(result.id()).isNotNull();
		assertThat(result.status()).isEqualTo(ReservationStatus.CONFIRMED);
		ReservationDetailsResult persisted = reservationService.get(result.id(), user.getId());
		assertThat(persisted.id()).isEqualTo(result.id());
		assertThat(persisted.eventId()).isEqualTo(result.eventId());
		assertThat(persisted.eventName()).isEqualTo("Workshop de Arquitetura de Software");
		assertThat(persisted.startsAt()).isEqualTo(Instant.parse("2026-08-15T12:00:00Z"));
		assertThat(persisted.location()).isEqualTo("Online");
		assertThat(persisted.status()).isEqualTo(result.status());
		assertThat(reservedCount(AVAILABLE_EVENT_ID)).isEqualTo(1);
		assertThat(reservationCount(AVAILABLE_EVENT_ID)).isEqualTo(1);
		assertThat(notificationRepository.count()).isEqualTo(1);
		assertThat(notificationRepository.findAll().get(0)).satisfies(notification -> {
			assertThat(notification.getDestination()).isEqualTo("maria@example.com");
			assertThat(notification.getPayload()).contains("\"participantName\": \"Maria Silva\"");
		});
	}

	@Test
	void rejectsFullEventWithoutCreatingReservation() {
		User user = persistUser("Maria Silva", "maria@example.com");
		jdbcClient.sql("UPDATE events SET reserved_count = capacity WHERE id = :eventId")
				.param("eventId", FULL_EVENT_ID)
				.update();

		assertThatThrownBy(() -> reservationService.create(command(FULL_EVENT_ID, user.getId())))
				.isInstanceOf(EventFullException.class);

		assertThat(reservedCount(FULL_EVENT_ID)).isEqualTo(1);
		assertThat(reservationCount(FULL_EVENT_ID)).isZero();
		assertThat(notificationRepository.count()).isZero();
	}

	@Test
	void rejectsDuplicateUserAndRollsBackCapacityIncrement() {
		User user = persistUser("Maria Silva", "maria@example.com");
		reservationService.create(command(AVAILABLE_EVENT_ID, user.getId()));

		assertThatThrownBy(() -> reservationService.create(command(AVAILABLE_EVENT_ID, user.getId())))
				.isInstanceOf(UserAlreadyReservedException.class);

		assertThat(reservedCount(AVAILABLE_EVENT_ID)).isEqualTo(1);
		assertThat(reservationCount(AVAILABLE_EVENT_ID)).isEqualTo(1);
		assertThat(notificationRepository.count()).isEqualTo(1);
	}

	@Test
	void rejectsUnknownEventWithoutCreatingReservation() {
		User user = persistUser("Maria Silva", "maria@example.com");
		UUID unknownEventId = UUID.fromString("00000000-0000-0000-0000-000000000099");

		assertThatThrownBy(() -> reservationService.create(command(unknownEventId, user.getId())))
				.isInstanceOf(EventNotFoundException.class);

		assertThat(reservationCount(unknownEventId)).isZero();
	}

	@Test
	void hidesReservationOwnedByAnotherUser() {
		User owner = persistUser("Maria Silva", "maria@example.com");
		User stranger = persistUser("Joao Silva", "joao@example.com");
		ReservationResult reservation = reservationService.create(command(AVAILABLE_EVENT_ID, owner.getId()));

		assertThatThrownBy(() -> reservationService.get(reservation.id(), stranger.getId()))
				.isInstanceOf(com.yuri.eventreservation.reservation.exception.ReservationNotFoundException.class);
	}

	@Test
	void listsOnlyUserReservationsNewestFirst() {
		User owner = persistUser("Maria Silva", "maria@example.com");
		User anotherUser = persistUser("Joao Silva", "joao@example.com");
		ReservationResult first = reservationService.create(command(AVAILABLE_EVENT_ID, owner.getId()));
		ReservationResult second = reservationService.create(command(FULL_EVENT_ID, owner.getId()));
		reservationService.create(command(AVAILABLE_EVENT_ID, anotherUser.getId()));

		assertThat(reservationService.listByUser(owner.getId()))
				.extracting(ReservationDetailsResult::id)
				.containsExactly(second.id(), first.id());
		assertThat(reservationService.listByUser(UUID.randomUUID())).isEmpty();
	}

	private CreateReservationCommand command(UUID eventId, UUID userId) {
		return new CreateReservationCommand(eventId, userId);
	}

	private User persistUser(String name, String email) {
		return userRepository.saveAndFlush(new User(name, email, "{noop}password", Instant.now()));
	}

	private int reservedCount(UUID eventId) {
		return jdbcClient.sql("SELECT reserved_count FROM events WHERE id = :eventId")
				.param("eventId", eventId)
				.query(Integer.class)
				.single();
	}

	private int reservationCount(UUID eventId) {
		return jdbcClient.sql("SELECT COUNT(*) FROM reservations WHERE event_id = :eventId")
				.param("eventId", eventId)
				.query(Integer.class)
				.single();
	}

}
