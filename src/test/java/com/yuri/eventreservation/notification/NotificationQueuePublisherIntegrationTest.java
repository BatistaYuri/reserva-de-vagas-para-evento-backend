package com.yuri.eventreservation.notification;
import static org.assertj.core.api.Assertions.assertThat;
import java.util.UUID;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.notification.config.NotificationQueueConfiguration;
import com.yuri.eventreservation.notification.service.NotificationQueuePublisher;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
class NotificationQueuePublisherIntegrationTest extends PostgreSQLIntegrationTest {

	private static final RabbitMQContainer RABBITMQ = new RabbitMQContainer(
			DockerImageName.parse("rabbitmq:4.1-alpine"));

	static {
		RABBITMQ.start();
	}

	@Autowired
	private NotificationQueuePublisher publisher;
	@Autowired
	private RabbitTemplate rabbitTemplate;

	@DynamicPropertySource
	static void configureRabbitMQ(DynamicPropertyRegistry registry) {
		registry.add("spring.rabbitmq.host", RABBITMQ::getHost);
		registry.add("spring.rabbitmq.port", RABBITMQ::getAmqpPort);
		registry.add("spring.rabbitmq.username", RABBITMQ::getAdminUsername);
		registry.add("spring.rabbitmq.password", RABBITMQ::getAdminPassword);
	}

	@Test
	void publishesOnlyNotificationIdAndReceivesBrokerConfirmation() {
		UUID notificationId = UUID.randomUUID();

		publisher.publish(notificationId);

		assertThat(rabbitTemplate.receiveAndConvert(NotificationQueueConfiguration.QUEUE, 5000))
				.isEqualTo(notificationId.toString());
	}
}
