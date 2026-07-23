package com.yuri.eventreservation.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitUnavailableTest {

	@Test
	void allowsRequestWhenRedisCheckFails() throws Exception {
		RedisRateLimiter rateLimiter = mock(RedisRateLimiter.class);
		when(rateLimiter.acquire(anyString(), anyInt(), any(Duration.class)))
				.thenThrow(new IllegalStateException("Redis unavailable"));
		var properties = new RateLimitProperties(
				true, false, Duration.ofMinutes(1), 60);
		var filter = new RateLimitFilter(rateLimiter, properties);
		var request = new MockHttpServletRequest("GET", "/api/v1/health");
		var response = new MockHttpServletResponse();
		var chain = new MockFilterChain();

		filter.doFilter(request, response, chain);

		assertThat(chain.getRequest()).isSameAs(request);
		assertThat(response.getStatus()).isEqualTo(200);
	}
}
