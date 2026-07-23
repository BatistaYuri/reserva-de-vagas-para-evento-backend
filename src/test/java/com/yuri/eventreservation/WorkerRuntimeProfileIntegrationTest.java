package com.yuri.eventreservation;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.security.web.FilterChainProxy;

@SpringBootTest(
		properties = "spring.profiles.active=worker",
		webEnvironment = SpringBootTest.WebEnvironment.NONE)
class WorkerRuntimeProfileIntegrationTest extends PostgreSQLIntegrationTest {

	@Autowired
	private ApplicationContext applicationContext;

	@Test
	void startsWorkerWithoutApiOrWebServer() {
		assertThat(applicationContext).isNotInstanceOf(WebApplicationContext.class);
		assertThat(applicationContext.getBeansOfType(AuthController.class)).isEmpty();
		assertThat(applicationContext.getBeansOfType(EventController.class)).isEmpty();
		assertThat(applicationContext.getBeansOfType(HealthController.class)).isEmpty();
		assertThat(applicationContext.getBeansOfType(ReservationController.class)).isEmpty();
		assertThat(applicationContext.getBeansOfType(FilterChainProxy.class)).isEmpty();
		assertThat(applicationContext.getBeansOfType(RateLimitFilter.class)).isEmpty();
		assertThat(applicationContext.getBeansOfType(NotificationQueuePublisher.class)).hasSize(1);
		assertThat(applicationContext.getBeansOfType(PendingNotificationPublisher.class)).hasSize(1);
		assertThat(applicationContext.getBeansOfType(NotificationQueueConsumer.class)).hasSize(1);
		assertThat(applicationContext.getBeansOfType(NotificationDeliveryService.class)).hasSize(1);
		assertThat(applicationContext.getBeansOfType(RedisConnectionFactory.class)).isEmpty();
		assertThat(applicationContext.getBeansOfType(CacheManager.class)).isEmpty();
	}
}
