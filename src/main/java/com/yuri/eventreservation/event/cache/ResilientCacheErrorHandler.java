package com.yuri.eventreservation.event.cache;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;

class ResilientCacheErrorHandler implements CacheErrorHandler {

	private static final Logger LOGGER = LoggerFactory.getLogger(ResilientCacheErrorHandler.class);

	@Override
	public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
		logFailure("read", cache);
	}

	@Override
	public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
		logFailure("write", cache);
	}

	@Override
	public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
		logFailure("eviction", cache);
	}

	@Override
	public void handleCacheClearError(RuntimeException exception, Cache cache) {
		logFailure("clear", cache);
	}

	private void logFailure(String operation, Cache cache) {
		LOGGER.warn("Cache {} failed for {}", operation, cache.getName());
	}
}
