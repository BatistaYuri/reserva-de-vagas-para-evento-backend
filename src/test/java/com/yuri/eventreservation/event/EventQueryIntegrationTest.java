package com.yuri.eventreservation.event;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.Instant;
import java.util.UUID;
import com.yuri.eventreservation.event.exception.EventNotFoundException;
import com.yuri.eventreservation.event.service.EventService;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class EventQueryIntegrationTest extends PostgreSQLIntegrationTest {

	private static final UUID FIRST_EVENT_ID =
			UUID.fromString("00000000-0000-0000-0000-000000000001");

	@Autowired
	private EventService eventService;

	@Test
	void listsInitialEventsOrderedByStartDate() {
		var events = eventService.listEvents();

		assertThat(events).hasSize(3);
		assertThat(events)
				.extracting(event -> event.getId())
				.containsExactly(
						FIRST_EVENT_ID,
						UUID.fromString("00000000-0000-0000-0000-000000000002"),
						UUID.fromString("00000000-0000-0000-0000-000000000003")
				);
	}

	@Test
	void getsInitialEventById() {
		var event = eventService.getEvent(FIRST_EVENT_ID);

		assertThat(event.getName()).isEqualTo("Workshop de Arquitetura de Software");
		assertThat(event.getStartsAt()).isEqualTo(Instant.parse("2026-08-15T12:00:00Z"));
		assertThat(event.getLocation()).isEqualTo("Online");
		assertThat(event.getCapacity()).isEqualTo(3);
		assertThat(event.getAvailableSpots()).isEqualTo(3);
	}

	@Test
	void rejectsUnknownEventId() {
		var unknownEventId = UUID.fromString("00000000-0000-0000-0000-000000000099");

		assertThatThrownBy(() -> eventService.getEvent(unknownEventId))
				.isInstanceOf(EventNotFoundException.class)
				.hasMessage("Event not found: " + unknownEventId);
	}
}
