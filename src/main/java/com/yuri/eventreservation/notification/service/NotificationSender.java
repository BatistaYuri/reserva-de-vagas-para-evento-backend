package com.yuri.eventreservation.notification.service;
import com.yuri.eventreservation.notification.model.NotificationChannel;

public interface NotificationSender {
	NotificationChannel channel();
	NotificationSendResult send(NotificationSendCommand command);
}
