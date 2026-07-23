package com.yuri.eventreservation.notification.service;
import java.util.Optional;
import java.util.UUID;
import com.yuri.eventreservation.notification.repository.AcquiredNotification;
import com.yuri.eventreservation.notification.repository.NotificationAcquisitionRepository;
import com.yuri.eventreservation.notification.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("worker | default")
public class NotificationProcessingService {

	private final NotificationRepository notificationRepository;
	private final NotificationAcquisitionRepository acquisitionRepository;

	public NotificationProcessingService(
			NotificationRepository notificationRepository,
			NotificationAcquisitionRepository acquisitionRepository) {
		this.notificationRepository = notificationRepository;
		this.acquisitionRepository = acquisitionRepository;
	}

	@Transactional
	public Optional<AcquiredNotification> acquire(UUID notificationId) {
		return acquisitionRepository.acquireForProcessing(notificationId);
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
