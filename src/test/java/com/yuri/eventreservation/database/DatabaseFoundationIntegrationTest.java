package com.yuri.eventreservation.database;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
class DatabaseFoundationIntegrationTest extends PostgreSQLIntegrationTest {

	@Autowired
	private JdbcClient jdbcClient;

	@Test
	void contextLoadsWithMigrationsAndInitialEvents() {
		var appliedMigrations = jdbcClient.sql("""
				SELECT COUNT(*)
				FROM flyway_schema_history
				WHERE success = TRUE
				""")
				.query(Integer.class)
				.single();

		var eventCount = jdbcClient.sql("SELECT COUNT(*) FROM events")
				.query(Integer.class)
				.single();

		assertThat(appliedMigrations).isEqualTo(2);
		assertThat(eventCount).isEqualTo(3);
	}
}
