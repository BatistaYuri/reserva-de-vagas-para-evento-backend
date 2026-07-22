package com.yuri.eventreservation.event.cache;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.reservation.dto.CreateReservationCommand;
import com.yuri.eventreservation.reservation.exception.EventFullException;
import com.yuri.eventreservation.reservation.exception.UserAlreadyReservedException;
import com.yuri.eventreservation.reservation.service.ReservationService;
import com.yuri.eventreservation.event.service.EventService;
import com.yuri.eventreservation.user.model.User;
import com.yuri.eventreservation.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
class EventCatalogCacheIntegrationTest extends PostgreSQLIntegrationTest {

	private static final UUID FIRST_EVENT_ID =
			UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final UUID CAPACITY_ONE_EVENT_ID =
			UUID.fromString("00000000-0000-0000-0000-000000000003");
	private static final String ORIGINAL_NAME = "Workshop de Arquitetura de Software";
	private static final String UPDATED_NAME = "Updated Architecture Workshop";
	private static final String REDIS_KEY = "event-reservation::events:list:v1::all";
	private static final GenericContainer<?> REDIS =
			new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
					.withExposedPorts(6379);

	static {
		REDIS.start();
	}

	@DynamicPropertySource
	static void configureRedis(DynamicPropertyRegistry registry) {
		registry.add("spring.data.redis.host", REDIS::getHost);
		registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
		registry.add("event.catalog-cache.ttl", () -> "2s");
	}

	@Autowired
	private EventService eventService;
	@Autowired
	private CacheManager cacheManager;
	@Autowired
	private JdbcClient jdbcClient;
	@Autowired
	private StringRedisTemplate redisTemplate;
	@Autowired
	private ReservationService reservationService;
	@Autowired
	private UserRepository userRepository;

	@BeforeEach
	@AfterEach
	void resetCatalogAndCache() {
		jdbcClient.sql("DELETE FROM notifications").update();
		jdbcClient.sql("DELETE FROM reservations").update();
		jdbcClient.sql("DELETE FROM users").update();
		jdbcClient.sql("UPDATE events SET reserved_count = 0").update();
		jdbcClient.sql("UPDATE events SET name = :name WHERE id = :eventId")
				.param("name", ORIGINAL_NAME)
				.param("eventId", FIRST_EVENT_ID)
				.update();
		cacheManager.getCache(EventCatalogCache.NAME).evict(EventCatalogCache.KEY);
	}

	@Test
	void servesCachedSnapshotUntilEntryIsEvicted() {
		assertThat(firstEventName()).isEqualTo(ORIGINAL_NAME);
		updateFirstEventName();
		assertThat(persistedFirstEventName()).isEqualTo(UPDATED_NAME);

		assertThat(firstEventName()).isEqualTo(ORIGINAL_NAME);

		cacheManager.getCache(EventCatalogCache.NAME).evict(EventCatalogCache.KEY);
		assertThat(redisTemplate.hasKey(REDIS_KEY)).isFalse();
		assertThat(firstEventName()).isEqualTo(UPDATED_NAME);
	}

	@Test
	void storesJsonWithConfiguredPrefixAndTtl() {
		eventService.listEvents();

		assertThat(redisTemplate.keys("*")).isEqualTo(Set.of(REDIS_KEY));
		String cachedJson = redisTemplate.opsForValue().get(REDIS_KEY);
		assertThat(cachedJson)
				.contains(ORIGINAL_NAME, "available")
				.doesNotContain("capacity", "availableSpots", "reservedCount", "createdAt");
		assertThat(redisTemplate.getExpire(REDIS_KEY, TimeUnit.MILLISECONDS))
				.isPositive()
				.isLessThanOrEqualTo(2000L);
	}

	@Test
	void rebuildsCatalogAfterTtlExpires() throws Exception {
		assertThat(firstEventName()).isEqualTo(ORIGINAL_NAME);
		updateFirstEventName();

		long deadline = System.nanoTime() + Duration.ofSeconds(4).toNanos();
		String currentName = firstEventName();
		while (!UPDATED_NAME.equals(currentName) && System.nanoTime() < deadline) {
			Thread.sleep(50);
			currentName = firstEventName();
		}

		assertThat(currentName).isEqualTo(UPDATED_NAME);
	}

	@Test
	void keepsCatalogCachedWhileEventStillHasSpots() {
		eventService.listEvents();
		User user = persistUser("available@example.com");

		reservationService.create(new CreateReservationCommand(FIRST_EVENT_ID, user.getId()));

		assertThat(redisTemplate.hasKey(REDIS_KEY)).isTrue();
		assertThat(eventAvailability(FIRST_EVENT_ID)).isTrue();
		assertThat(reservedCount(FIRST_EVENT_ID)).isEqualTo(1);
	}

	@Test
	void evictsCatalogAfterLastSpotCommits() {
		setReservedCountToOneBeforeCapacity(FIRST_EVENT_ID);
		assertThat(eventAvailability(FIRST_EVENT_ID)).isTrue();
		User user = persistUser("last-spot@example.com");

		reservationService.create(new CreateReservationCommand(FIRST_EVENT_ID, user.getId()));

		assertThat(redisTemplate.hasKey(REDIS_KEY)).isFalse();
		assertThat(eventAvailability(FIRST_EVENT_ID)).isFalse();
		assertThat(reservedCount(FIRST_EVENT_ID)).isEqualTo(3);
		assertThat(reservationCount(FIRST_EVENT_ID)).isEqualTo(1);
		assertThat(notificationCount()).isEqualTo(1);
	}

	@Test
	void doesNotEvictCatalogWhenSoldOutTransitionRollsBack() {
		User user = persistUser("duplicate@example.com");
		reservationService.create(new CreateReservationCommand(CAPACITY_ONE_EVENT_ID, user.getId()));
		jdbcClient.sql("UPDATE events SET reserved_count = 0 WHERE id = :eventId")
				.param("eventId", CAPACITY_ONE_EVENT_ID)
				.update();
		assertThat(eventAvailability(CAPACITY_ONE_EVENT_ID)).isTrue();

		org.assertj.core.api.Assertions.assertThatThrownBy(() -> reservationService.create(
				new CreateReservationCommand(CAPACITY_ONE_EVENT_ID, user.getId())))
				.isInstanceOf(UserAlreadyReservedException.class);

		assertThat(redisTemplate.hasKey(REDIS_KEY)).isTrue();
		assertThat(eventAvailability(CAPACITY_ONE_EVENT_ID)).isTrue();
		assertThat(reservedCount(CAPACITY_ONE_EVENT_ID)).isZero();
		assertThat(reservationCount(CAPACITY_ONE_EVENT_ID)).isEqualTo(1);
		assertThat(notificationCount()).isEqualTo(1);
	}

	@Test
	void evictsOnceCapacityOneEventSellsOutUnderConcurrency() throws Exception {
		eventService.listEvents();
		int requestCount = 6;
		var users = new ArrayList<User>(requestCount);
		for (int index = 0; index < requestCount; index++) {
			users.add(persistUser("concurrent-cache-" + index + "@example.com"));
		}
		var ready = new CountDownLatch(requestCount);
		var start = new CountDownLatch(1);
		var executor = Executors.newFixedThreadPool(requestCount);

		try {
			var futures = new ArrayList<java.util.concurrent.Future<Boolean>>(requestCount);
			for (User user : users) {
				futures.add(executor.submit(() -> {
					ready.countDown();
					if (!start.await(10, TimeUnit.SECONDS)) {
						throw new IllegalStateException("Concurrent reservations did not start in time");
					}
					try {
						reservationService.create(new CreateReservationCommand(
								CAPACITY_ONE_EVENT_ID, user.getId()));
						return true;
					}
					catch (EventFullException exception) {
						return false;
					}
				}));
			}

			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			var results = new ArrayList<Boolean>(requestCount);
			for (var future : futures) {
				results.add(future.get(15, TimeUnit.SECONDS));
			}

			assertThat(results).containsOnly(true, false);
			assertThat(results).filteredOn(Boolean.TRUE::equals).hasSize(1);
			assertThat(redisTemplate.hasKey(REDIS_KEY)).isFalse();
			assertThat(eventAvailability(CAPACITY_ONE_EVENT_ID)).isFalse();
			assertThat(reservedCount(CAPACITY_ONE_EVENT_ID)).isEqualTo(1);
			assertThat(reservationCount(CAPACITY_ONE_EVENT_ID)).isEqualTo(1);
			assertThat(notificationCount()).isEqualTo(1);
		}
		finally {
			start.countDown();
			executor.shutdownNow();
		}
	}

	private String firstEventName() {
		return eventService.listEvents().get(0).name();
	}

	private boolean eventAvailability(UUID eventId) {
		return eventService.listEvents().stream()
				.filter(event -> event.id().equals(eventId))
				.findFirst()
				.orElseThrow()
				.available();
	}

	private User persistUser(String email) {
		return userRepository.saveAndFlush(new User(
				"Cache Participant", email, "{noop}password", Instant.now()));
	}

	private void setReservedCountToOneBeforeCapacity(UUID eventId) {
		jdbcClient.sql("UPDATE events SET reserved_count = capacity - 1 WHERE id = :eventId")
				.param("eventId", eventId)
				.update();
	}

	private int reservedCount(UUID eventId) {
		return jdbcClient.sql("SELECT reserved_count FROM events WHERE id = :eventId")
				.param("eventId", eventId)
				.query(Integer.class)
				.single();
	}

	private int reservationCount(UUID eventId) {
		return jdbcClient.sql("SELECT COUNT(*) FROM reservations WHERE event_id = :eventId")
				.param("eventId", eventId)
				.query(Integer.class)
				.single();
	}

	private int notificationCount() {
		return jdbcClient.sql("SELECT COUNT(*) FROM notifications")
				.query(Integer.class)
				.single();
	}

	private void updateFirstEventName() {
		jdbcClient.sql("UPDATE events SET name = :name WHERE id = :eventId")
				.param("name", UPDATED_NAME)
				.param("eventId", FIRST_EVENT_ID)
				.update();
	}

	private String persistedFirstEventName() {
		return jdbcClient.sql("SELECT name FROM events WHERE id = :eventId")
				.param("eventId", FIRST_EVENT_ID)
				.query(String.class)
				.single();
	}
}
