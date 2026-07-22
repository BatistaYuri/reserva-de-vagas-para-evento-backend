package com.yuri.eventreservation.notification.sender;
import java.util.UUID;

public record NotificationSendCommand(
		UUID notificationId,
		String destination,
		String payload) {
}
