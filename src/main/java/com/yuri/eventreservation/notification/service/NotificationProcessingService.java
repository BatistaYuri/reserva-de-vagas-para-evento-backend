package com.yuri.eventreservation.notification.service;
import java.util.UUID;
import com.yuri.eventreservation.notification.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("worker | default")
public class NotificationProcessingService {

	private final NotificationRepository notificationRepository;

	public NotificationProcessingService(NotificationRepository notificationRepository) {
		this.notificationRepository = notificationRepository;
	}

	@Transactional
	public boolean acquire(UUID notificationId) {
		return notificationRepository.acquireForProcessing(notificationId) == 1;
	}

	@Transactional
	public void markSent(UUID notificationId) {
		if (notificationRepository.markSent(notificationId) != 1) {
			throw new IllegalStateException("Notification is not processing");
		}
	}

	@Transactional
	public void markFailed(UUID notificationId, String error) {
		if (notificationRepository.markFailed(notificationId, error) != 1) {
			throw new IllegalStateException("Notification is not processing");
		}
	}
}
