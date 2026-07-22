package com.yuri.eventreservation.notification.service;
import java.util.List;
import java.util.UUID;
import com.yuri.eventreservation.notification.model.Notification;
import com.yuri.eventreservation.notification.repository.NotificationRepository;
import com.yuri.eventreservation.notification.sender.NotificationSendCommand;
import com.yuri.eventreservation.notification.sender.NotificationSendResult;
import com.yuri.eventreservation.notification.sender.NotificationSender;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Profile;

@Service
@Profile("worker | default")
public class NotificationDeliveryService {

	private final NotificationRepository notificationRepository;
	private final NotificationProcessingService processingService;
	private final List<NotificationSender> senders;

	public NotificationDeliveryService(NotificationRepository notificationRepository, NotificationProcessingService processingService, List<NotificationSender> senders) {
		this.notificationRepository = notificationRepository;
		this.processingService = processingService;
		this.senders = senders;
	}

	public void deliver(UUID notificationId) {
		Notification notification = notificationRepository.findById(notificationId)
				.orElseThrow(() -> new IllegalStateException("Acquired notification was not found"));
		NotificationSender sender = findSender(notification);
		NotificationSendResult result;

		try {
			result = sender.send(toCommand(notification));
		}
		catch (RuntimeException exception) {
			processingService.markFailed(notificationId, "UNEXPECTED_SENDER_FAILURE");
			return;
		}

		if (result == NotificationSendResult.SUCCESS) {
			processingService.markSent(notificationId);
		}
		else {
			processingService.markFailed(notificationId, result.name());
		}
	}

	private NotificationSender findSender(Notification notification) {
		return senders.stream()
				.filter(sender -> sender.channel() == notification.getChannel())
				.findFirst()
				.orElseThrow(() -> new IllegalStateException(
						"No sender configured for channel " + notification.getChannel()));
	}

	private NotificationSendCommand toCommand(Notification notification) {
		return new NotificationSendCommand(
				notification.getId(),
				notification.getDestination(),
				notification.getPayload());
	}
}
