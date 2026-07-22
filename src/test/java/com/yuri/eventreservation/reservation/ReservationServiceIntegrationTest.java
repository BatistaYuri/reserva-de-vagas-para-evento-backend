package com.yuri.eventreservation.reservation;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.util.UUID;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.event.exception.EventNotFoundException;
import com.yuri.eventreservation.notification.repository.NotificationRepository;
import com.yuri.eventreservation.reservation.dto.CreateReservationCommand;
import com.yuri.eventreservation.reservation.dto.ReservationResult;
import com.yuri.eventreservation.reservation.exception.EventFullException;
import com.yuri.eventreservation.reservation.exception.ParticipantAlreadyReservedException;
import com.yuri.eventreservation.reservation.model.ReservationStatus;
import com.yuri.eventreservation.reservation.service.ReservationService;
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

	@BeforeEach
	@AfterEach
	void resetReservationsAndCapacity() {
		jdbcClient.sql("DELETE FROM notifications").update();
		jdbcClient.sql("DELETE FROM reservations").update();
		jdbcClient.sql("UPDATE events SET reserved_count = 0").update();
	}

	@Test
	void createsReservationAndIncrementsCapacityAtomically() {
		ReservationResult result = reservationService.create(command(
				AVAILABLE_EVENT_ID, "  Maria Silva  ", "  MARIA@EXAMPLE.COM  "));

		assertThat(result.id()).isNotNull();
		assertThat(result.participantName()).isEqualTo("Maria Silva");
		assertThat(result.participantEmail()).isEqualTo("maria@example.com");
		assertThat(result.status()).isEqualTo(ReservationStatus.CONFIRMED);
		ReservationResult persisted = reservationService.get(result.id());
		assertThat(persisted.id()).isEqualTo(result.id());
		assertThat(persisted.eventId()).isEqualTo(result.eventId());
		assertThat(persisted.participantEmail()).isEqualTo(result.participantEmail());
		assertThat(persisted.status()).isEqualTo(result.status());
		assertThat(reservedCount(AVAILABLE_EVENT_ID)).isEqualTo(1);
		assertThat(reservationCount(AVAILABLE_EVENT_ID)).isEqualTo(1);
		assertThat(notificationRepository.count()).isEqualTo(1);
	}

	@Test
	void rejectsFullEventWithoutCreatingReservation() {
		jdbcClient.sql("UPDATE events SET reserved_count = capacity WHERE id = :eventId")
				.param("eventId", FULL_EVENT_ID)
				.update();

		assertThatThrownBy(() -> reservationService.create(command(
				FULL_EVENT_ID, "Maria Silva", "maria@example.com")))
				.isInstanceOf(EventFullException.class);

		assertThat(reservedCount(FULL_EVENT_ID)).isEqualTo(1);
		assertThat(reservationCount(FULL_EVENT_ID)).isZero();
		assertThat(notificationRepository.count()).isZero();
	}

	@Test
	void rejectsDuplicateParticipantAndRollsBackCapacityIncrement() {
		reservationService.create(command(
				AVAILABLE_EVENT_ID, "Maria Silva", "maria@example.com"));

		assertThatThrownBy(() -> reservationService.create(command(
				AVAILABLE_EVENT_ID, "Maria Souza", "  MARIA@EXAMPLE.COM ")))
				.isInstanceOf(ParticipantAlreadyReservedException.class);

		assertThat(reservedCount(AVAILABLE_EVENT_ID)).isEqualTo(1);
		assertThat(reservationCount(AVAILABLE_EVENT_ID)).isEqualTo(1);
		assertThat(notificationRepository.count()).isEqualTo(1);
	}

	@Test
	void rejectsUnknownEventWithoutCreatingReservation() {
		UUID unknownEventId = UUID.fromString("00000000-0000-0000-0000-000000000099");

		assertThatThrownBy(() -> reservationService.create(command(
				unknownEventId, "Maria Silva", "maria@example.com")))
				.isInstanceOf(EventNotFoundException.class);

		assertThat(reservationCount(unknownEventId)).isZero();
	}

	private CreateReservationCommand command(UUID eventId, String name, String email) {
		return new CreateReservationCommand(eventId, name, email);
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
