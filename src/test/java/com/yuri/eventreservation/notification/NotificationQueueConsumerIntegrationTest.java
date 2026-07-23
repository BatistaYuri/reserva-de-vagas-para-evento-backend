package com.yuri.eventreservation.notification;
import static org.assertj.core.api.Assertions.assertThat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.notification.model.NotificationStatus;
import com.yuri.eventreservation.notification.model.NotificationChannel;
import com.yuri.eventreservation.notification.repository.NotificationRepository;
import com.yuri.eventreservation.notification.service.NotificationProcessingService;
import com.yuri.eventreservation.reservation.dto.CreateReservationCommand;
import com.yuri.eventreservation.reservation.service.ReservationService;
import com.yuri.eventreservation.user.model.User;
import com.yuri.eventreservation.user.repository.UserRepository;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
class NotificationQueueConsumerIntegrationTest extends PostgreSQLIntegrationTest {

	private static final UUID EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

	@Autowired
	private ReservationService reservationService;
	@Autowired
	private NotificationRepository notificationRepository;
	@Autowired
	private NotificationProcessingService processingService;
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
	void ignoresDuplicateMessageAfterAcquisition() {
		UUID notificationId = createPendingNotification();

		assertThat(processingService.acquire(notificationId))
				.hasValueSatisfying(acquired -> {
					assertThat(acquired.id()).isEqualTo(notificationId);
					assertThat(acquired.channel()).isEqualTo(NotificationChannel.EMAIL);
					assertThat(acquired.destination()).isEqualTo("maria@example.com");
					assertThat(acquired.payload()).contains("\"participantName\": \"Maria Silva\"");
				});
		assertThat(processingService.acquire(notificationId)).isEmpty();
		assertProcessing(notificationId);
	}

	@Test
	void allowsOnlyOneConcurrentConsumerToAcquireNotification() throws Exception {
		UUID notificationId = createPendingNotification();
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(2);

		try {
			Future<Boolean> first = executor.submit(() -> acquireTogether(notificationId, ready, start));
			Future<Boolean> second = executor.submit(() -> acquireTogether(notificationId, ready, start));
			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();

			assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS))).containsExactlyInAnyOrder(true, false);
			assertProcessing(notificationId);
		}
		finally {
			start.countDown();
			executor.shutdownNow();
		}
	}

	private boolean acquireTogether(UUID notificationId, CountDownLatch ready, CountDownLatch start) throws InterruptedException {
		ready.countDown();
		if (!start.await(10, TimeUnit.SECONDS)) {
			throw new IllegalStateException("Concurrent consumers did not start in time");
		}
		return processingService.acquire(notificationId).isPresent();
	}

	private UUID createPendingNotification() {
		User user = userRepository.saveAndFlush(new User(
				"Maria Silva", "maria@example.com", "{noop}password", Instant.now()));
		reservationService.create(new CreateReservationCommand(EVENT_ID, user.getId()));
		return notificationRepository.findAll().get(0).getId();
	}

	private void assertProcessing(UUID notificationId) {
		assertThat(notificationRepository.findById(notificationId))
				.hasValueSatisfying(notification -> {
					assertThat(notification.getStatus()).isEqualTo(NotificationStatus.PROCESSING);
					assertThat(notification.getLockedAt()).isNotNull();
				});
	}
}
