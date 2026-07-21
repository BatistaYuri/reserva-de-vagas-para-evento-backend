package com.yuri.eventreservation.reservation.model;
import static org.assertj.core.api.Assertions.assertThat;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReservationTest {

	@Test
	void createsConfirmedReservationAndNormalizesParticipant() {
		UUID eventId = UUID.randomUUID();
		Instant createdAt = Instant.parse("2026-07-21T12:00:00Z");

		Reservation reservation = new Reservation(
				eventId,
				"  Maria Silva  ",
				"  MARIA.SILVA@Example.COM  ",
				createdAt
		);

		assertThat(reservation.getId()).isNotNull();
		assertThat(reservation.getEventId()).isEqualTo(eventId);
		assertThat(reservation.getParticipantName()).isEqualTo("Maria Silva");
		assertThat(reservation.getParticipantEmail()).isEqualTo("maria.silva@example.com");
		assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
		assertThat(reservation.getCreatedAt()).isEqualTo(createdAt);
	}
}
