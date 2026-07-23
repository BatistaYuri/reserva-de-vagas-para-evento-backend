package com.yuri.eventreservation.reservation.service;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.yuri.eventreservation.event.exception.EventNotFoundException;
import com.yuri.eventreservation.event.service.EventCapacityResult;
import com.yuri.eventreservation.event.service.EventCapacityService;
import com.yuri.eventreservation.notification.service.NotificationService;
import com.yuri.eventreservation.reservation.dto.CreateReservationCommand;
import com.yuri.eventreservation.reservation.dto.ReservationDetailsResult;
import com.yuri.eventreservation.reservation.dto.ReservationResult;
import com.yuri.eventreservation.reservation.exception.EventFullException;
import com.yuri.eventreservation.reservation.exception.UserAlreadyReservedException;
import com.yuri.eventreservation.reservation.exception.ReservationNotFoundException;
import com.yuri.eventreservation.reservation.model.Reservation;
import com.yuri.eventreservation.reservation.repository.ReservationRepository;
import com.yuri.eventreservation.user.service.UserProfile;
import com.yuri.eventreservation.user.service.UserProfileService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationService {

	private static final String USER_UNIQUE_CONSTRAINT = "uq_reservations_event_user";
	private final ReservationRepository reservationRepository;
	private final EventCapacityService eventCapacityService;
	private final NotificationService notificationService;
	private final UserProfileService userProfileService;

	public ReservationService(
			ReservationRepository reservationRepository,
			EventCapacityService eventCapacityService,
			NotificationService notificationService,
			UserProfileService userProfileService) {
		this.reservationRepository = reservationRepository;
		this.eventCapacityService = eventCapacityService;
		this.notificationService = notificationService;
		this.userProfileService = userProfileService;
	}

	@Transactional(isolation = Isolation.READ_COMMITTED)
	public ReservationResult create(CreateReservationCommand command) {
		UserProfile user = userProfileService.get(command.userId());
		reserveEventSpot(command.eventId());

		Reservation reservation = new Reservation(
				command.eventId(),
				command.userId(),
				Instant.now()
		);

		try {
			Reservation saved = reservationRepository.saveAndFlush(reservation);
			notificationService.registerReservationConfirmation(
					saved.getId(),
					saved.getEventId(),
					user.name(),
					user.email(),
					saved.getCreatedAt());
			return ReservationResult.from(saved);
		}
		catch (DataIntegrityViolationException exception) {
			if (causedByConstraint(exception, USER_UNIQUE_CONSTRAINT)) {
				throw new UserAlreadyReservedException(command.eventId());
			}
			throw exception;
		}
	}

	@Transactional(readOnly = true)
	public ReservationDetailsResult get(UUID reservationId, UUID userId) {
		return reservationRepository.findDetailsByIdAndUserId(reservationId, userId)
				.orElseThrow(() -> new ReservationNotFoundException(reservationId));
	}

	@Transactional(readOnly = true)
	public List<ReservationDetailsResult> listByUser(UUID userId) {
		return reservationRepository.findAllDetailsByUserId(userId);
	}

	private void reserveEventSpot(UUID eventId) {
		EventCapacityResult result = eventCapacityService.reserveSpot(eventId);
		if (result == EventCapacityResult.EVENT_NOT_FOUND) {
			throw new EventNotFoundException(eventId);
		}
		if (result == EventCapacityResult.EVENT_FULL) {
			throw new EventFullException(eventId);
		}
	}

	private boolean causedByConstraint(Throwable exception, String constraintName) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause.getMessage() != null && cause.getMessage().contains(constraintName)) {
				return true;
			}
		}
		return false;
	}
}
