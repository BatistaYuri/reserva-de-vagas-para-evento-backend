package com.yuri.eventreservation.reservation.service;
import java.time.Instant;
import java.util.UUID;
import com.yuri.eventreservation.event.exception.EventNotFoundException;
import com.yuri.eventreservation.event.service.EventCapacityResult;
import com.yuri.eventreservation.event.service.EventCapacityService;
import com.yuri.eventreservation.notification.service.NotificationService;
import com.yuri.eventreservation.reservation.dto.CreateReservationCommand;
import com.yuri.eventreservation.reservation.dto.ReservationResult;
import com.yuri.eventreservation.reservation.exception.EventFullException;
import com.yuri.eventreservation.reservation.exception.ParticipantAlreadyReservedException;
import com.yuri.eventreservation.reservation.exception.ReservationNotFoundException;
import com.yuri.eventreservation.reservation.model.Reservation;
import com.yuri.eventreservation.reservation.repository.ReservationRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationService {

	private static final String PARTICIPANT_UNIQUE_CONSTRAINT = "uq_reservations_event_participant_email";
	private final ReservationRepository reservationRepository;
	private final EventCapacityService eventCapacityService;
	private final NotificationService notificationService;

	public ReservationService(
			ReservationRepository reservationRepository,
			EventCapacityService eventCapacityService,
			NotificationService notificationService) {
		this.reservationRepository = reservationRepository;
		this.eventCapacityService = eventCapacityService;
		this.notificationService = notificationService;
	}

	@Transactional(isolation = Isolation.READ_COMMITTED)
	public ReservationResult create(CreateReservationCommand command) {
		reserveEventSpot(command.eventId());

		Reservation reservation = new Reservation(
				command.eventId(),
				command.participantName(),
				command.participantEmail(),
				Instant.now()
		);

		try {
			Reservation saved = reservationRepository.saveAndFlush(reservation);
			notificationService.registerReservationConfirmation(
					saved.getId(),
					saved.getEventId(),
					saved.getParticipantName(),
					saved.getParticipantEmail(),
					saved.getCreatedAt());
			return ReservationResult.from(saved);
		}
		catch (DataIntegrityViolationException exception) {
			if (causedByConstraint(exception, PARTICIPANT_UNIQUE_CONSTRAINT)) {
				throw new ParticipantAlreadyReservedException(command.eventId());
			}
			throw exception;
		}
	}

	@Transactional(readOnly = true)
	public ReservationResult get(UUID reservationId) {
		return reservationRepository.findById(reservationId)
				.map(ReservationResult::from)
				.orElseThrow(() -> new ReservationNotFoundException(reservationId));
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
