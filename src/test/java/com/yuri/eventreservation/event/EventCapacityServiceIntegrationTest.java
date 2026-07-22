package com.yuri.eventreservation.event;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.event.service.EventCapacityResult;
import com.yuri.eventreservation.event.service.EventCapacityService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
class EventCapacityServiceIntegrationTest extends PostgreSQLIntegrationTest {

	private static final UUID CAPACITY_ONE_EVENT_ID =
			UUID.fromString("00000000-0000-0000-0000-000000000003");
	private static final UUID CAPACITY_THREE_EVENT_ID =
			UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final UUID UNKNOWN_EVENT_ID =
			UUID.fromString("00000000-0000-0000-0000-000000000099");

	@Autowired
	private EventCapacityService eventCapacityService;
	@Autowired
	private JdbcClient jdbcClient;

	@BeforeEach
	@AfterEach
	void resetCapacity() {
		jdbcClient.sql("UPDATE events SET reserved_count = 0").update();
	}

	@Test
	void reportsReservationWithoutSellingOutWhenSpotsRemain() {
		assertThat(eventCapacityService.reserveSpot(CAPACITY_THREE_EVENT_ID))
				.isEqualTo(EventCapacityResult.RESERVED);
		assertThat(reservedCount(CAPACITY_THREE_EVENT_ID)).isEqualTo(1);
	}

	@Test
	void reportsReservationThatConsumesLastSpot() {
		jdbcClient.sql("UPDATE events SET reserved_count = capacity - 1 WHERE id = :eventId")
				.param("eventId", CAPACITY_THREE_EVENT_ID)
				.update();

		assertThat(eventCapacityService.reserveSpot(CAPACITY_THREE_EVENT_ID))
				.isEqualTo(EventCapacityResult.RESERVED_AND_SOLD_OUT);
		assertThat(reservedCount(CAPACITY_THREE_EVENT_ID)).isEqualTo(3);
	}

	@Test
	void distinguishesFullEventFromUnknownEvent() {
		jdbcClient.sql("UPDATE events SET reserved_count = capacity WHERE id = :eventId")
				.param("eventId", CAPACITY_ONE_EVENT_ID)
				.update();

		assertThat(eventCapacityService.reserveSpot(CAPACITY_ONE_EVENT_ID))
				.isEqualTo(EventCapacityResult.EVENT_FULL);
		assertThat(eventCapacityService.reserveSpot(UNKNOWN_EVENT_ID))
				.isEqualTo(EventCapacityResult.EVENT_NOT_FOUND);
		assertThat(reservedCount(CAPACITY_ONE_EVENT_ID)).isEqualTo(1);
	}

	@Test
	void reportsSoldOutTransitionExactlyOnceUnderConcurrency() throws Exception {
		int requestCount = 8;
		var ready = new CountDownLatch(requestCount);
		var start = new CountDownLatch(1);
		var executor = Executors.newFixedThreadPool(requestCount);

		try {
			var futures = new ArrayList<java.util.concurrent.Future<EventCapacityResult>>(requestCount);
			for (int index = 0; index < requestCount; index++) {
				futures.add(executor.submit(() -> {
					ready.countDown();
					if (!start.await(10, TimeUnit.SECONDS)) {
						throw new IllegalStateException("Concurrent operations did not start in time");
					}
					return eventCapacityService.reserveSpot(CAPACITY_ONE_EVENT_ID);
				}));
			}

			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();

			var results = new ArrayList<EventCapacityResult>(requestCount);
			for (var future : futures) {
				results.add(future.get(15, TimeUnit.SECONDS));
			}

			assertThat(results).containsOnly(
					EventCapacityResult.RESERVED_AND_SOLD_OUT,
					EventCapacityResult.EVENT_FULL);
			assertThat(results).filteredOn(EventCapacityResult.RESERVED_AND_SOLD_OUT::equals)
					.hasSize(1);
			assertThat(results).filteredOn(EventCapacityResult.EVENT_FULL::equals)
					.hasSize(requestCount - 1);
			assertThat(reservedCount(CAPACITY_ONE_EVENT_ID)).isEqualTo(1);
		}
		finally {
			start.countDown();
			executor.shutdownNow();
		}
	}

	private int reservedCount(UUID eventId) {
		return jdbcClient.sql("SELECT reserved_count FROM events WHERE id = :eventId")
				.param("eventId", eventId)
				.query(Integer.class)
				.single();
	}
}
