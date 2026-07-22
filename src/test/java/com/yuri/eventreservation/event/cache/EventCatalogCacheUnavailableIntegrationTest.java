package com.yuri.eventreservation.event.cache;

import static org.assertj.core.api.Assertions.assertThat;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.event.service.EventService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
		"spring.data.redis.host=127.0.0.1",
		"spring.data.redis.port=1",
		"spring.data.redis.connect-timeout=100ms",
		"spring.data.redis.timeout=100ms"
})
class EventCatalogCacheUnavailableIntegrationTest extends PostgreSQLIntegrationTest {

	@Autowired
	private EventService eventService;

	@Test
	void fallsBackToPostgreSqlWhenRedisIsUnavailable() {
		assertThat(eventService.listEvents())
				.hasSize(3)
				.extracting(event -> event.id())
				.doesNotContainNull();
	}
}
