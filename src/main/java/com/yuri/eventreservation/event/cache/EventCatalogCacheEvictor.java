package com.yuri.eventreservation.event.cache;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("api | default")
class EventCatalogCacheEvictor {

	@CacheEvict(cacheNames = EventCatalogCache.NAME, key = "'" + EventCatalogCache.KEY + "'")
	public void evict() {
	}
}
