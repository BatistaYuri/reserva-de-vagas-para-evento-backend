package com.yuri.eventreservation.notification;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.Instant;
import java.util.UUID;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.notification.model.NotificationChannel;
import com.yuri.eventreservation.notification.model.Notification;
import com.yuri.eventreservation.notification.model.NotificationStatus;
import com.yuri.eventreservation.notification.repository.NotificationRepository;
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
class NotificationPersistenceIntegrationTest extends PostgreSQLIntegrationTest {

	private static final UUID EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

	@Autowired
	private NotificationRepository notificationRepository;
	@Autowired
	private ReservationRepository reservationRepository;
	@Autowired
	private JdbcClient jdbcClient;
	@Autowired
	private UserRepository userRepository;

	@BeforeEach
	@AfterEach
	void cleanMutableState() {
		jdbcClient.sql("DELETE FROM notifications").update();
		jdbcClient.sql("DELETE FROM reservations").update();
		jdbcClient.sql("DELETE FROM users").update();
		jdbcClient.sql("UPDATE events SET reserved_count = 0").update();
	}

	@Test
	void persistsPendingEmailNotificationWithJsonPayload() {
		Reservation reservation = persistReservation("notification@example.com");
		Instant createdAt = Instant.parse("2026-07-22T12:00:00Z");
		String payload = """
				{"reservationId":"%s","participantName":"%s"}
				""".formatted(reservation.getId(), "Notification Participant").strip();

		Notification saved = notificationRepository.saveAndFlush(new Notification(
				reservation.getId(),
				NotificationChannel.EMAIL,
				"notification@example.com",
				"RESERVATION_CONFIRMED",
				payload,
				createdAt));

		assertThat(notificationRepository.findById(saved.getId()))
				.hasValueSatisfying(found -> {
					assertThat(found.getReservationId()).isEqualTo(reservation.getId());
					assertThat(found.getChannel()).isEqualTo(NotificationChannel.EMAIL);
					assertThat(found.getDestination()).isEqualTo("notification@example.com");
					assertThat(found.getTemplate()).isEqualTo("RESERVATION_CONFIRMED");
					assertThat(found.getPayload()).contains(
							"\"reservationId\": \"" + reservation.getId() + "\"",
							"\"participantName\": \"Notification Participant\"");
					assertThat(found.getStatus()).isEqualTo(NotificationStatus.PENDING);
					assertThat(found.getCreatedAt()).isEqualTo(createdAt);
				});
	}

	@Test
	void rejectsEquivalentNotificationForSameReservation() {
		Reservation reservation = persistReservation("unique-notification@example.com");
		notificationRepository.saveAndFlush(notification(reservation.getId()));
		assertThatThrownBy(() -> notificationRepository.saveAndFlush(notification(reservation.getId())))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void rejectsNotificationForUnknownReservation() {
		UUID unknownReservationId = UUID.fromString("00000000-0000-0000-0000-000000000099");
		assertThatThrownBy(() -> notificationRepository.saveAndFlush(notification(unknownReservationId)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	private Reservation persistReservation(String email) {
		User user = userRepository.saveAndFlush(new User(
				"Notification Participant", email, "{noop}password", Instant.now()));
		return reservationRepository.saveAndFlush(new Reservation(
				EVENT_ID,
				user.getId(),
				Instant.now()));
	}

	private Notification notification(UUID reservationId) {
		return new Notification(
				reservationId,
				NotificationChannel.EMAIL,
				"participant@example.com",
				"RESERVATION_CONFIRMED",
				"{\"reservationId\":\"" + reservationId + "\"}",
				Instant.now());
	}
}
