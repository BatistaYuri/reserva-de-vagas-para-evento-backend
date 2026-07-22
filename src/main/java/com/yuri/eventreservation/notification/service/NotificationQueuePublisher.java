package com.yuri.eventreservation.notification.service;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import com.yuri.eventreservation.notification.config.NotificationQueueConfiguration;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

@Component
@Profile("worker | default")
public class NotificationQueuePublisher {

	private static final Duration CONFIRMATION_TIMEOUT = Duration.ofSeconds(5);
	private final RabbitTemplate rabbitTemplate;

	public NotificationQueuePublisher(RabbitTemplate rabbitTemplate) {
		this.rabbitTemplate = rabbitTemplate;
	}

	public void publish(UUID notificationId) {
		CorrelationData correlationData = new CorrelationData(notificationId.toString());
		rabbitTemplate.convertAndSend(
				NotificationQueueConfiguration.EXCHANGE,
				NotificationQueueConfiguration.ROUTING_KEY,
				notificationId.toString(),
				correlationData);

		try {
			CorrelationData.Confirm confirmation = correlationData.getFuture()
					.get(CONFIRMATION_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
			if (!confirmation.ack()) {
				throw new AmqpException("RabbitMQ rejected notification " + notificationId);
			}
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new AmqpException("Interrupted while confirming notification " + notificationId, exception);
		}
		catch (Exception exception) {
			throw new AmqpException("Could not confirm notification " + notificationId, exception);
		}
	}
}
