package com.yuri.eventreservation.reservation.controller;

import java.util.List;
import java.util.UUID;

import com.yuri.eventreservation.reservation.dto.CreateReservationCommand;
import com.yuri.eventreservation.reservation.dto.ReservationDetailsResponse;
import com.yuri.eventreservation.reservation.dto.ReservationResponse;
import com.yuri.eventreservation.reservation.dto.ReservationResult;
import com.yuri.eventreservation.reservation.service.ReservationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api | default")
@RequestMapping("/api/v1")
public class ReservationController {

	private final ReservationService reservationService;

	public ReservationController(ReservationService reservationService) {
		this.reservationService = reservationService;
	}

	@PostMapping("/events/{eventId}/reservations")
	public ResponseEntity<ReservationResponse> create(@PathVariable UUID eventId, @AuthenticationPrincipal Jwt jwt) {
		ReservationResult result = reservationService.create(new CreateReservationCommand(
				eventId,
				userId(jwt)));
		return ResponseEntity.status(HttpStatus.CREATED).body(ReservationResponse.from(result));
	}

	@GetMapping("/reservations/{reservationId}")
	public ReservationDetailsResponse get(@PathVariable UUID reservationId, @AuthenticationPrincipal Jwt jwt) {
		return ReservationDetailsResponse.from(reservationService.get(reservationId, userId(jwt)));
	}

	@GetMapping("/reservations")
	public List<ReservationDetailsResponse> list(@AuthenticationPrincipal Jwt jwt) {
		return reservationService.listByUser(userId(jwt)).stream()
				.map(ReservationDetailsResponse::from)
				.toList();
	}

	private UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}
}
