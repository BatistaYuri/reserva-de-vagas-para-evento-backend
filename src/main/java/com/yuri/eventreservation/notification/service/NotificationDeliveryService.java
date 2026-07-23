package com.yuri.eventreservation.notification.service;
import java.util.List;
import java.util.UUID;
import com.yuri.eventreservation.notification.repository.AcquiredNotification;
import com.yuri.eventreservation.notification.sender.NotificationSendCommand;
import com.yuri.eventreservation.notification.sender.NotificationSendResult;
import com.yuri.eventreservation.notification.sender.NotificationSender;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Profile;

@Service
@Profile("worker | default")
public class NotificationDeliveryService {

	private final NotificationProcessingService processingService;
	private final List<NotificationSender> senders;

	public NotificationDeliveryService(
			NotificationProcessingService processingService,
			List<NotificationSender> senders) {
		this.processingService = processingService;
		this.senders = senders;
	}

	public void deliver(AcquiredNotification notification) {
		UUID notificationId = notification.id();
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

	private NotificationSender findSender(AcquiredNotification notification) {
		return senders.stream()
				.filter(sender -> sender.channel() == notification.channel())
				.findFirst()
				.orElseThrow(() -> new IllegalStateException(
						"No sender configured for channel " + notification.channel()));
	}

	private NotificationSendCommand toCommand(AcquiredNotification notification) {
		return new NotificationSendCommand(
				notification.id(),
				notification.destination(),
				notification.payload());
	}
}
