package com.yuri.eventreservation.notification.worker;
import java.util.List;
import com.yuri.eventreservation.notification.model.Notification;
import com.yuri.eventreservation.notification.model.NotificationStatus;
import com.yuri.eventreservation.notification.queue.NotificationQueuePublisher;
import com.yuri.eventreservation.notification.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Profile;

@Service
@Profile("worker | default")
public class PendingNotificationPublisher {

	private static final Logger LOGGER = LoggerFactory.getLogger(PendingNotificationPublisher.class);
	private final NotificationRepository notificationRepository;
	private final NotificationQueuePublisher queuePublisher;

	public PendingNotificationPublisher(NotificationRepository notificationRepository, NotificationQueuePublisher queuePublisher) {
		this.notificationRepository = notificationRepository;
		this.queuePublisher = queuePublisher;
	}

	public int publishBatch(int batchSize) {
		if (batchSize <= 0) {
			throw new IllegalArgumentException("batchSize must be greater than zero");
		}

		int published = 0;
		List<Notification> notifications = notificationRepository.findByStatusOrderByCreatedAtAsc(
				NotificationStatus.PENDING,
				PageRequest.of(0, batchSize));

		for (Notification notification : notifications) {
			try {
				queuePublisher.publish(notification.getId());
				published++;
			}
			catch (RuntimeException exception) {
				LOGGER.warn("Could not publish notification {}", notification.getId(), exception);
			}
		}
		return published;
	}
}
