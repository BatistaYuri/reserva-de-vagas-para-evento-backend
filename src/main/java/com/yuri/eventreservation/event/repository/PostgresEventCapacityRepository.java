package com.yuri.eventreservation.event.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class PostgresEventCapacityRepository implements EventCapacityRepository {

	private final JdbcClient jdbcClient;

	PostgresEventCapacityRepository(JdbcClient jdbcClient) {
		this.jdbcClient = jdbcClient;
	}

	@Override
	public Optional<Boolean> incrementReservedCountIfAvailable(UUID eventId) {
		return jdbcClient.sql("""
				UPDATE events
				SET reserved_count = reserved_count + 1
				WHERE id = :eventId
				  AND reserved_count < capacity
				RETURNING reserved_count = capacity
				""")
				.param("eventId", eventId)
				.query(Boolean.class)
				.optional();
	}
}
