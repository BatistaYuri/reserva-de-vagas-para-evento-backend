package com.yuri.eventreservation.notification.service;
import java.time.Instant;
import java.util.UUID;
import com.yuri.eventreservation.notification.model.Notification;
import com.yuri.eventreservation.notification.model.NotificationChannel;
import com.yuri.eventreservation.notification.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class NotificationService {

	private static final String RESERVATION_CONFIRMED_TEMPLATE = "RESERVATION_CONFIRMED";
	private final NotificationRepository notificationRepository;
	private final ObjectMapper objectMapper;

	public NotificationService(NotificationRepository notificationRepository, ObjectMapper objectMapper) {
		this.notificationRepository = notificationRepository;
		this.objectMapper = objectMapper;
	}

	public void registerReservationConfirmation(UUID reservationId, UUID eventId, String participantName, String participantEmail, Instant createdAt) {
		Notification notification = new Notification(
				reservationId,
				NotificationChannel.EMAIL,
				participantEmail,
				RESERVATION_CONFIRMED_TEMPLATE,
				serializePayload(reservationId, eventId, participantName),
				createdAt);

		notificationRepository.saveAndFlush(notification);
	}

	private String serializePayload(UUID reservationId, UUID eventId, String participantName) {
		try {
			return objectMapper.writeValueAsString(new ReservationConfirmationPayload(
					reservationId,
					eventId,
					participantName));
		}
		catch (JacksonException exception) {
			throw new IllegalStateException("Could not serialize reservation confirmation", exception);
		}
	}

	private record ReservationConfirmationPayload(UUID reservationId, UUID eventId, String participantName) {}
}
