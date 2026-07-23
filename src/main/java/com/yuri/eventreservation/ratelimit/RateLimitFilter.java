package com.yuri.eventreservation.ratelimit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public final class RateLimitFilter extends OncePerRequestFilter {

	private static final Logger LOGGER = LoggerFactory.getLogger(RateLimitFilter.class);
	private final RedisRateLimiter rateLimiter;
	private final RateLimitProperties properties;

	RateLimitFilter(RedisRateLimiter rateLimiter, RateLimitProperties properties) {
		this.rateLimiter = rateLimiter;
		this.properties = properties;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !properties.enabled() || !request.getRequestURI().startsWith("/api/v1/");
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		String key = "event-reservation::rate-limit::" + hash(identityFor(request));

		try {
			var result = rateLimiter.acquire(key, properties.limit(), properties.window());
			if (!result.allowed()) {
				long retryAfterSeconds = Math.max(
						1, TimeUnit.MILLISECONDS.toSeconds(result.retryAfterMillis() + 999));
				response.setStatus(429);
				response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
				return;
			}
		}
		catch (RuntimeException exception) {
			LOGGER.warn("Rate limit check failed; allowing request");
		}

		filterChain.doFilter(request, response);
	}

	private String identityFor(HttpServletRequest request) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication != null && authentication.isAuthenticated()
				&& !"anonymousUser".equals(authentication.getPrincipal())) {
			return "user:" + authentication.getName();
		}
		return "ip:" + clientIp(request);
	}

	private String clientIp(HttpServletRequest request) {
		if (properties.trustForwardedFor()) {
			String forwardedFor = request.getHeader("X-Forwarded-For");
			if (forwardedFor != null && !forwardedFor.isBlank()) {
				return forwardedFor.split(",", 2)[0].trim();
			}
		}
		return request.getRemoteAddr();
	}

	private String hash(String identity) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256")
					.digest(identity.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is unavailable", exception);
		}
	}
}
