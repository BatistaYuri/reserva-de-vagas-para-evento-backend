package com.yuri.eventreservation.notification.service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

@Component
@Profile("worker | default")
class PendingNotificationPublisherScheduler {

	private final PendingNotificationPublisher publisher;
	private final int batchSize;

	PendingNotificationPublisherScheduler(PendingNotificationPublisher publisher, @Value("${notification.publisher-batch-size:100}") int batchSize) {
		this.publisher = publisher;
		this.batchSize = batchSize;
	}

	@Scheduled(
			initialDelayString = "${notification.publisher-interval:5000}",
			fixedDelayString = "${notification.publisher-interval:5000}")
	void publishPendingNotifications() {
		publisher.publishBatch(batchSize);
	}
}
