package com.yuri.eventreservation.event.cache;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.event.service.EventService;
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
		registry.add("event.catalog-cache.ttl", () -> "500ms");
	}

	@Autowired
	private EventService eventService;
	@Autowired
	private CacheManager cacheManager;
	@Autowired
	private JdbcClient jdbcClient;
	@Autowired
	private StringRedisTemplate redisTemplate;

	@BeforeEach
	@AfterEach
	void resetCatalogAndCache() {
		jdbcClient.sql("UPDATE events SET name = :name, reserved_count = 0 WHERE id = :eventId")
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
				.isLessThanOrEqualTo(500L);
	}

	@Test
	void rebuildsCatalogAfterTtlExpires() throws Exception {
		assertThat(firstEventName()).isEqualTo(ORIGINAL_NAME);
		updateFirstEventName();

		long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
		String currentName = firstEventName();
		while (!UPDATED_NAME.equals(currentName) && System.nanoTime() < deadline) {
			Thread.sleep(50);
			currentName = firstEventName();
		}

		assertThat(currentName).isEqualTo(UPDATED_NAME);
	}

	private String firstEventName() {
		return eventService.listEvents().get(0).name();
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
