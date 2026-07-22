package com.yuri.eventreservation.notification;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.time.Instant;
import java.util.UUID;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.notification.model.Notification;
import com.yuri.eventreservation.notification.model.NotificationChannel;
import com.yuri.eventreservation.notification.model.NotificationStatus;
import com.yuri.eventreservation.notification.repository.NotificationRepository;
import com.yuri.eventreservation.notification.service.NotificationDeliveryService;
import com.yuri.eventreservation.notification.service.NotificationProcessingService;
import com.yuri.eventreservation.notification.sender.NotificationSendCommand;
import com.yuri.eventreservation.notification.sender.NotificationSendResult;
import com.yuri.eventreservation.notification.sender.SimulatedEmailNotificationSender;
import com.yuri.eventreservation.notification.worker.NotificationQueueConsumer;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class NotificationDeliveryIntegrationTest extends PostgreSQLIntegrationTest {

	private static final UUID EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

	@Autowired
	private ReservationService reservationService;
	@Autowired
	private NotificationRepository notificationRepository;
	@Autowired
	private NotificationProcessingService processingService;
	@Autowired
	private NotificationDeliveryService deliveryService;
	@MockitoBean
	private SimulatedEmailNotificationSender emailSender;
	@Autowired
	private JdbcClient jdbcClient;
	@Autowired
	private UserRepository userRepository;

	@BeforeEach
	void configureSender() {
		when(emailSender.channel()).thenReturn(NotificationChannel.EMAIL);
	}

	@BeforeEach
	@AfterEach
	void cleanMutableState() {
		jdbcClient.sql("DELETE FROM notifications").update();
		jdbcClient.sql("DELETE FROM reservations").update();
		jdbcClient.sql("DELETE FROM users").update();
		jdbcClient.sql("UPDATE events SET reserved_count = 0").update();
	}

	@Test
	void sendsAndMarksNotificationAsSent() {
		Notification notification = createPendingNotification();
		when(emailSender.send(any())).thenReturn(NotificationSendResult.SUCCESS);
		NotificationQueueConsumer consumer = consumer();

		consumer.consume(notification.getId().toString());

		Notification persisted = notificationRepository.findById(notification.getId()).orElseThrow();
		assertThat(persisted.getStatus()).isEqualTo(NotificationStatus.SENT);
		assertThat(persisted.getSentAt()).isNotNull();
		assertThat(persisted.getLockedAt()).isNull();
		verify(emailSender).send(org.mockito.ArgumentMatchers.argThat(
				command -> command.notificationId().equals(notification.getId())));
	}

	@Test
	void marksDeliveryFailureAsFailed() {
		Notification notification = createPendingNotification();
		when(emailSender.send(any())).thenReturn(NotificationSendResult.FAILURE);

		consumer().consume(notification.getId().toString());

		Notification persisted = notificationRepository.findById(notification.getId()).orElseThrow();
		assertThat(persisted.getStatus()).isEqualTo(NotificationStatus.FAILED);
		assertThat(persisted.getLastError()).isEqualTo("FAILURE");
		assertThat(persisted.getLockedAt()).isNull();
	}

	@Test
	void reservationRequestDoesNotCallSender() {
		createPendingNotification();

		verify(emailSender, never()).send(any(NotificationSendCommand.class));
		assertThat(notificationRepository.findAll().get(0).getStatus()).isEqualTo(NotificationStatus.PENDING);
	}

	private Notification createPendingNotification() {
		User user = userRepository.saveAndFlush(new User(
				"Maria Silva", "maria@example.com", "{noop}password", Instant.now()));
		reservationService.create(new CreateReservationCommand(
				EVENT_ID,
				user.getId()));
		return notificationRepository.findAll().get(0);
	}

	private NotificationQueueConsumer consumer() {
		return new NotificationQueueConsumer(processingService, deliveryService);
	}
}
