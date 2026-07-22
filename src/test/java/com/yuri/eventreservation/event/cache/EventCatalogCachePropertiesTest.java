package com.yuri.eventreservation.event.cache;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class EventCatalogCachePropertiesTest {

	@Test
	void rejectsNonPositiveTtl() {
		assertThatThrownBy(() -> new EventCatalogCacheProperties(Duration.ZERO))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessage("Event catalog cache TTL must be positive");
	}
}
