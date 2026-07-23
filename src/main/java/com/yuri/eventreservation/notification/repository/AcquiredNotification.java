package com.yuri.eventreservation.notification.repository;

import java.util.UUID;

import com.yuri.eventreservation.notification.model.NotificationChannel;

public record AcquiredNotification(
		UUID id,
		NotificationChannel channel,
		String destination,
		String payload) {
}
