package com.yuri.eventreservation.event.cache;

import java.util.Set;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

@Configuration(proxyBeanMethods = false)
@EnableCaching
@Profile("api | default")
@EnableConfigurationProperties(EventCatalogCacheProperties.class)
class EventCatalogCacheConfiguration implements CachingConfigurer {

	private static final String KEY_PREFIX = "event-reservation::";

	@Bean
	CacheManager redisCacheManager(
			RedisConnectionFactory connectionFactory,
			EventCatalogCacheProperties properties) {
		var valueSerializer = GenericJacksonJsonRedisSerializer.builder().build();
		var cacheConfiguration = RedisCacheConfiguration.defaultCacheConfig()
				.entryTtl(properties.ttl())
				.disableCachingNullValues()
				.computePrefixWith(cacheName -> KEY_PREFIX + cacheName + "::")
				.serializeKeysWith(RedisSerializationContext.SerializationPair
						.fromSerializer(new StringRedisSerializer()))
				.serializeValuesWith(RedisSerializationContext.SerializationPair
						.fromSerializer(valueSerializer));

		return RedisCacheManager.builder(connectionFactory)
				.cacheDefaults(cacheConfiguration)
				.initialCacheNames(Set.of(EventCatalogCache.NAME))
				.disableCreateOnMissingCache()
				.build();
	}

	@Bean
	@Override
	public CacheErrorHandler errorHandler() {
		return new ResilientCacheErrorHandler();
	}
}
