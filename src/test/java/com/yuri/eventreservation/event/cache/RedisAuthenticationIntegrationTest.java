package com.yuri.eventreservation.event.cache;

import static org.assertj.core.api.Assertions.assertThat;

import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(properties = "spring.profiles.active=api")
class RedisAuthenticationIntegrationTest extends PostgreSQLIntegrationTest {

	private static final String PASSWORD = "integration-test-password";
	private static final String KEY = "redis-authentication-test";
	private static final GenericContainer<?> REDIS =
			new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
					.withCommand("redis-server", "--requirepass", PASSWORD)
					.withExposedPorts(6379);

	static {
		REDIS.start();
	}

	@DynamicPropertySource
	static void configureRedisEnvironment(DynamicPropertyRegistry registry) {
		registry.add("REDIS_HOST", REDIS::getHost);
		registry.add("REDIS_PORT", () -> REDIS.getMappedPort(6379));
		registry.add("REDIS_PASSWORD", () -> PASSWORD);
	}

	@Autowired
	private StringRedisTemplate redisTemplate;

	@AfterEach
	void deleteTestKey() {
		redisTemplate.delete(KEY);
	}

	@Test
	void connectsUsingManagedRedisEnvironmentVariables() {
		redisTemplate.opsForValue().set(KEY, "connected");

		assertThat(redisTemplate.opsForValue().get(KEY)).isEqualTo("connected");
	}
}
