package com.yuri.eventreservation.notification.service;
import com.yuri.eventreservation.notification.model.NotificationChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

@Component
@Profile("worker | default")
public class SimulatedEmailNotificationSender implements NotificationSender {

	private static final Logger LOGGER = LoggerFactory.getLogger(SimulatedEmailNotificationSender.class);

	@Override
	public NotificationChannel channel() {
		return NotificationChannel.EMAIL;
	}

	@Override
	public NotificationSendResult send(NotificationSendCommand command) {
		LOGGER.info("Simulated email sent for notification {}", command.notificationId());
		return NotificationSendResult.SUCCESS;
	}
}
