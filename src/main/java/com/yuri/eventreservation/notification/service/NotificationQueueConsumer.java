package com.yuri.eventreservation.notification.service;
import java.util.UUID;
import com.yuri.eventreservation.notification.config.NotificationQueueConfiguration;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty( name = "notification.consumer-enabled", havingValue = "true", matchIfMissing = true)
public class NotificationQueueConsumer {

	private final NotificationProcessingService processingService;

	public NotificationQueueConsumer(NotificationProcessingService processingService) {
		this.processingService = processingService;
	}

	@RabbitListener(queues = NotificationQueueConfiguration.QUEUE, autoStartup = "${notification.consumer-enabled:true}")
	public void consume(String notificationId) {
		UUID parsedNotificationId;
		try {
			parsedNotificationId = UUID.fromString(notificationId);
		}
		catch (IllegalArgumentException exception) {
			throw new AmqpRejectAndDontRequeueException("Invalid notification ID", exception);
		}
		processingService.acquire(parsedNotificationId);
	}
}
