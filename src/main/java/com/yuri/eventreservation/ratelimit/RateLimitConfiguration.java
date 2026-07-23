package com.yuri.eventreservation.ratelimit;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration(proxyBeanMethods = false)
@Profile("api | default")
@EnableConfigurationProperties(RateLimitProperties.class)
class RateLimitConfiguration {

	@Bean
	RedisRateLimiter redisRateLimiter(StringRedisTemplate redisTemplate) {
		return new RedisRateLimiter(redisTemplate);
	}

	@Bean
	RateLimitFilter rateLimitFilter(
			RedisRateLimiter rateLimiter,
			RateLimitProperties properties) {
		return new RateLimitFilter(rateLimiter, properties);
	}

	@Bean
	FilterRegistrationBean<RateLimitFilter> disableServletRateLimitFilterRegistration(
			RateLimitFilter filter) {
		var registration = new FilterRegistrationBean<>(filter);
		registration.setEnabled(false);
		return registration;
	}
}
