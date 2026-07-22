package com.yuri.eventreservation.notification.worker;
import java.util.UUID;
import com.yuri.eventreservation.notification.config.NotificationQueueConfiguration;
import com.yuri.eventreservation.notification.service.NotificationDeliveryService;
import com.yuri.eventreservation.notification.service.NotificationProcessingService;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

@Component
@Profile("worker | default")
public class NotificationQueueConsumer {

	private final NotificationProcessingService processingService;
	private final NotificationDeliveryService deliveryService;

	public NotificationQueueConsumer(NotificationProcessingService processingService, NotificationDeliveryService deliveryService) {
		this.processingService = processingService;
		this.deliveryService = deliveryService;
	}

	@RabbitListener(queues = NotificationQueueConfiguration.QUEUE)
	public void consume(String notificationId) {
		UUID parsedNotificationId;
		try {
			parsedNotificationId = UUID.fromString(notificationId);
		}
		catch (IllegalArgumentException exception) {
			throw new AmqpRejectAndDontRequeueException("Invalid notification ID", exception);
		}
		if (processingService.acquire(parsedNotificationId)) {
			deliveryService.deliver(parsedNotificationId);
		}
	}
}
