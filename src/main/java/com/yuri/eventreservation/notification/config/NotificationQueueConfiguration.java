package com.yuri.eventreservation.notification.config;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("worker | default")
public class NotificationQueueConfiguration {

	public static final String EXCHANGE = "notification.exchange";
	public static final String QUEUE = "notification.send";
	public static final String ROUTING_KEY = "notification.send";

	@Bean
	DirectExchange notificationExchange() {
		return new DirectExchange(EXCHANGE, true, false);
	}

	@Bean
	Queue notificationQueue() {
		return new Queue(QUEUE, true);
	}

	@Bean
	Binding notificationBinding(DirectExchange notificationExchange, Queue notificationQueue) {
		return BindingBuilder.bind(notificationQueue).to(notificationExchange).with(ROUTING_KEY);
	}
}
