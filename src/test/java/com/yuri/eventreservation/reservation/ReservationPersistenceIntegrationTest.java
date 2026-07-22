package com.yuri.eventreservation.reservation;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.Instant;
import java.util.UUID;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.reservation.model.Reservation;
import com.yuri.eventreservation.reservation.repository.ReservationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

@SpringBootTest
class ReservationPersistenceIntegrationTest extends PostgreSQLIntegrationTest {

	private static final UUID EVENT_ID =UUID.fromString("00000000-0000-0000-0000-000000000001");

	@Autowired
	private ReservationRepository reservationRepository;

	@Test
	void persistsReservationWithNormalizedParticipant() {
		Reservation reservation = new Reservation(
				EVENT_ID,
				"  Maria Silva  ",
				"  PERSISTED@EXAMPLE.COM  ",
				Instant.now()
		);

		Reservation saved = reservationRepository.saveAndFlush(reservation);

		assertThat(reservationRepository.findById(saved.getId()))
				.hasValueSatisfying(found -> {
					assertThat(found.getParticipantName()).isEqualTo("Maria Silva");
					assertThat(found.getParticipantEmail()).isEqualTo("persisted@example.com");
				});
	}

	@Test
	void rejectsSameParticipantTwiceForAnEvent() {
		reservationRepository.saveAndFlush(new Reservation(
				EVENT_ID, "Maria Silva", "maria@example.com", Instant.now()));

		assertThatThrownBy(() -> reservationRepository.saveAndFlush(new Reservation(
				EVENT_ID, "Maria Souza", "  MARIA@EXAMPLE.COM ", Instant.now())))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void rejectsReservationForUnknownEvent() {
		UUID unknownEventId = UUID.fromString("00000000-0000-0000-0000-000000000099");

		assertThatThrownBy(() -> reservationRepository.saveAndFlush(new Reservation(
				unknownEventId, "Maria Silva", "other@example.com", Instant.now())))
				.isInstanceOf(DataIntegrityViolationException.class);
	}
}
