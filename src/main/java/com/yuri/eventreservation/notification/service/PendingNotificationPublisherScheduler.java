package com.yuri.eventreservation.notification.service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "notification.publisher-enabled", havingValue = "true", matchIfMissing = true)
class PendingNotificationPublisherScheduler {

	private final PendingNotificationPublisher publisher;
	private final int batchSize;

	PendingNotificationPublisherScheduler(PendingNotificationPublisher publisher, @Value("${notification.publisher-batch-size:100}") int batchSize) {
		this.publisher = publisher;
		this.batchSize = batchSize;
	}

	@Scheduled(initialDelay = 5000, fixedDelayString = "${notification.publisher-interval:5000}")
	void publishPendingNotifications() {
		publisher.publishBatch(batchSize);
	}
}
