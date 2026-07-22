package com.yuri.eventreservation.reservation.model;
import static org.assertj.core.api.Assertions.assertThat;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReservationTest {

	@Test
	void createsConfirmedReservationForUser() {
		UUID eventId = UUID.randomUUID();
		UUID userId = UUID.randomUUID();
		Instant createdAt = Instant.parse("2026-07-21T12:00:00Z");

		Reservation reservation = new Reservation(
				eventId,
				userId,
				createdAt
		);

		assertThat(reservation.getId()).isNotNull();
		assertThat(reservation.getEventId()).isEqualTo(eventId);
		assertThat(reservation.getUserId()).isEqualTo(userId);
		assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
		assertThat(reservation.getCreatedAt()).isEqualTo(createdAt);
	}
}
