package com.yuri.eventreservation.notification;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import java.time.Instant;
import java.util.UUID;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.notification.model.NotificationStatus;
import com.yuri.eventreservation.notification.repository.NotificationRepository;
import com.yuri.eventreservation.notification.queue.NotificationQueuePublisher;
import com.yuri.eventreservation.notification.worker.PendingNotificationPublisher;
import com.yuri.eventreservation.reservation.dto.CreateReservationCommand;
import com.yuri.eventreservation.reservation.service.ReservationService;
import com.yuri.eventreservation.user.model.User;
import com.yuri.eventreservation.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class PendingNotificationPublisherIntegrationTest extends PostgreSQLIntegrationTest {

	private static final UUID EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

	@Autowired
	private ReservationService reservationService;
	@Autowired
	private NotificationRepository notificationRepository;
	@Autowired
	private PendingNotificationPublisher pendingNotificationPublisher;
	@MockitoBean
	private NotificationQueuePublisher queuePublisher;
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
	void publishesPendingNotificationId() {
		var reservation = reservationService.create(new CreateReservationCommand(
				EVENT_ID, persistUser("maria@example.com").getId()));
		var notification = notificationRepository.findAll().get(0);

		assertThat(pendingNotificationPublisher.publishBatch(10)).isEqualTo(1);
		verify(queuePublisher).publish(notification.getId());
		assertThat(notification.getReservationId()).isEqualTo(reservation.id());
	}

	@Test
	void retriesPendingNotificationAfterBrokerFailure() {
		reservationService.create(new CreateReservationCommand(
				EVENT_ID, persistUser("retry@example.com").getId()));
		var notification = notificationRepository.findAll().get(0);

		doThrow(new AmqpConnectException(new IllegalStateException("broker unavailable"))).doNothing().when(queuePublisher).publish(notification.getId());
		assertThat(pendingNotificationPublisher.publishBatch(10)).isZero();
		assertThat(notificationRepository.findById(notification.getId())).hasValueSatisfying(
			found -> assertThat(found.getStatus()).isEqualTo(NotificationStatus.PENDING));

		assertThat(pendingNotificationPublisher.publishBatch(10)).isEqualTo(1);
		verify(queuePublisher, org.mockito.Mockito.times(2)).publish(notification.getId());
	}

	private User persistUser(String email) {
		return userRepository.saveAndFlush(new User("Maria Silva", email, "{noop}password", Instant.now()));
	}
}
