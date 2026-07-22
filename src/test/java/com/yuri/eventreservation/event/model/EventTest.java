package com.yuri.eventreservation.event.model;
import static org.assertj.core.api.Assertions.assertThat;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EventTest {

	@Test
	void calculatesAvailableSpots() {
		var event = new Event(
				UUID.randomUUID(),
				"Architecture Workshop",
				Instant.parse("2026-08-15T12:00:00Z"),
				"Online",
				3,
				1,
				Instant.now()
		);

		assertThat(event.getAvailableSpots()).isEqualTo(2);
		assertThat(event.isAvailable()).isTrue();
	}

	@Test
	void reportsUnavailableWhenCapacityIsFullyReserved() {
		var event = new Event(
				UUID.randomUUID(),
				"Architecture Workshop",
				Instant.parse("2026-08-15T12:00:00Z"),
				"Online",
				3,
				3,
				Instant.now()
		);

		assertThat(event.isAvailable()).isFalse();
	}
}
