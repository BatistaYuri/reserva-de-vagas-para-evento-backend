package com.yuri.eventreservation.reservation;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.Instant;
import java.util.UUID;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.reservation.model.Reservation;
import com.yuri.eventreservation.reservation.repository.ReservationRepository;
import com.yuri.eventreservation.user.model.User;
import com.yuri.eventreservation.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
class ReservationPersistenceIntegrationTest extends PostgreSQLIntegrationTest {

	private static final UUID EVENT_ID =UUID.fromString("00000000-0000-0000-0000-000000000001");

	@Autowired
	private ReservationRepository reservationRepository;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private JdbcClient jdbcClient;

	@BeforeEach
	@AfterEach
	void cleanMutableState() {
		reservationRepository.deleteAll();
		userRepository.deleteAll();
	}

	@Test
	void persistsReservationForUserWithoutParticipantColumns() {
		User user = persistUser("Maria Silva", "persisted@example.com");
		Reservation reservation = new Reservation(
				EVENT_ID,
				user.getId(),
				Instant.now()
		);

		Reservation saved = reservationRepository.saveAndFlush(reservation);

		assertThat(reservationRepository.findById(saved.getId()))
				.hasValueSatisfying(found -> assertThat(found.getUserId()).isEqualTo(user.getId()));
	}

	@Test
	void rejectsSameUserTwiceForAnEvent() {
		User user = persistUser("Maria Silva", "maria@example.com");
		reservationRepository.saveAndFlush(new Reservation(
				EVENT_ID, user.getId(), Instant.now()));

		assertThatThrownBy(() -> reservationRepository.saveAndFlush(new Reservation(
				EVENT_ID, user.getId(), Instant.now())))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void allowsDifferentUsersToReserveSameEvent() {
		User first = persistUser("Maria Silva", "maria@example.com");
		User second = persistUser("Joao Silva", "joao@example.com");

		reservationRepository.saveAndFlush(new Reservation(EVENT_ID, first.getId(), Instant.now()));
		reservationRepository.saveAndFlush(new Reservation(EVENT_ID, second.getId(), Instant.now()));

		assertThat(reservationRepository.count()).isEqualTo(2);
	}

	@Test
	void rejectsReservationForUnknownEvent() {
		UUID unknownEventId = UUID.fromString("00000000-0000-0000-0000-000000000099");

		assertThatThrownBy(() -> reservationRepository.saveAndFlush(new Reservation(
				unknownEventId, persistUser("Other", "other@example.com").getId(), Instant.now())))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void rejectsReservationForUnknownUser() {
		assertThatThrownBy(() -> reservationRepository.saveAndFlush(new Reservation(
				EVENT_ID, UUID.randomUUID(), Instant.now())))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void schemaStoresUserIdWithoutDuplicatingParticipantData() {
		assertThat(reservationColumnExists("user_id")).isTrue();
		assertThat(reservationColumnExists("participant_name")).isFalse();
		assertThat(reservationColumnExists("participant_email")).isFalse();
	}

	private boolean reservationColumnExists(String columnName) {
		return jdbcClient.sql("""
				SELECT EXISTS (
				    SELECT 1
				    FROM information_schema.columns
				    WHERE table_schema = 'public'
				      AND table_name = 'reservations'
				      AND column_name = :columnName
				)
				""")
				.param("columnName", columnName)
				.query(Boolean.class)
				.single();
	}

	private User persistUser(String name, String email) {
		return userRepository.saveAndFlush(new User(name, email, "{noop}password", Instant.now()));
	}
}
