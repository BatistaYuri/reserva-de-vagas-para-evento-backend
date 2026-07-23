package com.yuri.eventreservation.notification.repository;

import java.util.Optional;
import java.util.UUID;

import com.yuri.eventreservation.notification.model.NotificationChannel;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class PostgresNotificationAcquisitionRepository implements NotificationAcquisitionRepository {

	private final JdbcClient jdbcClient;

	PostgresNotificationAcquisitionRepository(JdbcClient jdbcClient) {
		this.jdbcClient = jdbcClient;
	}

	@Override
	public Optional<AcquiredNotification> acquireForProcessing(UUID notificationId) {
		return jdbcClient.sql("""
				UPDATE notifications
				SET status = 'PROCESSING',
				    locked_at = CURRENT_TIMESTAMP,
				    last_error = NULL
				WHERE id = :notificationId
				  AND status IN ('PENDING', 'RETRY')
				RETURNING id, channel, destination, payload
				""")
				.param("notificationId", notificationId)
				.query((resultSet, rowNumber) -> new AcquiredNotification(
						resultSet.getObject("id", UUID.class),
						NotificationChannel.valueOf(resultSet.getString("channel")),
						resultSet.getString("destination"),
						resultSet.getString("payload")))
				.optional();
	}
}
