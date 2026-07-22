package com.yuri.eventreservation.notification.service;
import java.util.UUID;

public record NotificationSendCommand(
		UUID notificationId,
		String destination,
		String payload) {
}
