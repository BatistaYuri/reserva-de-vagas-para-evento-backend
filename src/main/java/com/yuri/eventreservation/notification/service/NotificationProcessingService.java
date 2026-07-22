package com.yuri.eventreservation.notification.service;
import java.util.UUID;
import com.yuri.eventreservation.notification.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationProcessingService {

	private final NotificationRepository notificationRepository;

	public NotificationProcessingService(NotificationRepository notificationRepository) {
		this.notificationRepository = notificationRepository;
	}

	@Transactional
	public boolean acquire(UUID notificationId) {
		return notificationRepository.acquireForProcessing(notificationId) == 1;
	}
}
