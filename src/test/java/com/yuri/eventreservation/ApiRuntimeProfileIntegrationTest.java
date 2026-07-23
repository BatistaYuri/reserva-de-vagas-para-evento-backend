package com.yuri.eventreservation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import com.yuri.eventreservation.auth.controller.AuthController;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.event.controller.EventController;
import com.yuri.eventreservation.health.controller.HealthController;
import com.yuri.eventreservation.notification.service.NotificationDeliveryService;
import com.yuri.eventreservation.notification.queue.NotificationQueuePublisher;
import com.yuri.eventreservation.notification.worker.NotificationQueueConsumer;
import com.yuri.eventreservation.notification.worker.PendingNotificationPublisher;
import com.yuri.eventreservation.reservation.controller.ReservationController;
import com.yuri.eventreservation.ratelimit.RateLimitFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.security.web.FilterChainProxy;

@SpringBootTest(properties = "spring.profiles.active=api")
class ApiRuntimeProfileIntegrationTest extends PostgreSQLIntegrationTest {

	@Autowired
	private ApplicationContext applicationContext;

	@Test
	void startsApiWithoutWorkerComponents() {
		assertThat(applicationContext.getBeansOfType(AuthController.class)).hasSize(1);
		assertThat(applicationContext.getBeansOfType(EventController.class)).hasSize(1);
		assertThat(applicationContext.getBeansOfType(HealthController.class)).hasSize(1);
		assertThat(applicationContext.getBeansOfType(ReservationController.class)).hasSize(1);
		assertThat(applicationContext.getBeansOfType(FilterChainProxy.class)).hasSize(1);
		assertThat(applicationContext.getBeansOfType(RateLimitFilter.class)).hasSize(1);
		assertThat(applicationContext.getBeansOfType(NotificationQueuePublisher.class)).isEmpty();
		assertThat(applicationContext.getBeansOfType(PendingNotificationPublisher.class)).isEmpty();
		assertThat(applicationContext.getBeansOfType(NotificationQueueConsumer.class)).isEmpty();
		assertThat(applicationContext.getBeansOfType(NotificationDeliveryService.class)).isEmpty();
		assertThat(applicationContext.getBeansOfType(RedisConnectionFactory.class)).hasSize(1);
		assertThat(applicationContext.getBeansOfType(CacheManager.class))
				.hasSize(1)
				.allSatisfy((name, cacheManager) -> assertThat(cacheManager)
						.isInstanceOf(RedisCacheManager.class));
		var cacheManager = applicationContext.getBean(RedisCacheManager.class);
		assertThat(cacheManager.isAllowRuntimeCacheCreation()).isFalse();
		assertThat(cacheManager.getCacheNames()).containsExactly("events:list:v1");
		assertThat(cacheManager.getCacheConfigurations().get("events:list:v1")
				.getTtlFunction().getTimeToLive(null, null)).isEqualTo(Duration.ofSeconds(60));
	}
}
