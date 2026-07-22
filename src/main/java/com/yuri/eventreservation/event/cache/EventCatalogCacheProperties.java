package com.yuri.eventreservation.event.cache;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("event.catalog-cache")
public record EventCatalogCacheProperties(Duration ttl) {

	public EventCatalogCacheProperties {
		if (ttl == null || ttl.isZero() || ttl.isNegative()) {
			throw new IllegalArgumentException("Event catalog cache TTL must be positive");
		}
	}
}
