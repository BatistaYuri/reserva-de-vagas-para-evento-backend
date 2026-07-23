package com.yuri.eventreservation.ratelimit;

import java.time.Duration;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

final class RedisRateLimiter {

	private static final DefaultRedisScript<List> ACQUIRE_SCRIPT = new DefaultRedisScript<>("""
			local count = redis.call('INCR', KEYS[1])
			if count == 1 then
			  redis.call('PEXPIRE', KEYS[1], ARGV[1])
			end
			return {count, redis.call('PTTL', KEYS[1])}
			""", List.class);

	private final StringRedisTemplate redisTemplate;

	RedisRateLimiter(StringRedisTemplate redisTemplate) {
		this.redisTemplate = redisTemplate;
	}

	Result acquire(String key, int limit, Duration window) {
		@SuppressWarnings("unchecked")
		List<Long> values = redisTemplate.execute(
				ACQUIRE_SCRIPT, List.of(key), Long.toString(window.toMillis()));
		if (values == null || values.size() != 2) {
			throw new IllegalStateException("Redis returned an invalid rate-limit result");
		}
		return new Result(values.get(0) <= limit, Math.max(values.get(1), 0));
	}

	record Result(boolean allowed, long retryAfterMillis) {
	}
}
