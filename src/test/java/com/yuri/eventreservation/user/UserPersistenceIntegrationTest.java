package com.yuri.eventreservation.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.user.model.User;
import com.yuri.eventreservation.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

@SpringBootTest
class UserPersistenceIntegrationTest extends PostgreSQLIntegrationTest {

	@Autowired
	private UserRepository userRepository;

	@BeforeEach
	@AfterEach
	void deleteUsers() {
		userRepository.deleteAll();
	}

	@Test
	void persistsUserWithNormalizedIdentityData() {
		User saved = userRepository.saveAndFlush(new User(
				"  Maria Silva  ",
				"  PERSISTED@EXAMPLE.COM  ",
				"encoded-password",
				Instant.now()
		));

		assertThat(userRepository.findById(saved.getId()))
				.hasValueSatisfying(found -> {
					assertThat(found.getName()).isEqualTo("Maria Silva");
					assertThat(found.getEmail()).isEqualTo("persisted@example.com");
					assertThat(found.getPasswordHash()).isEqualTo("encoded-password");
				});
		assertThat(userRepository.findByEmail("persisted@example.com"))
				.hasValueSatisfying(found -> {
					assertThat(found.getId()).isEqualTo(saved.getId());
					assertThat(found.getEmail()).isEqualTo("persisted@example.com");
				});
	}

	@Test
	void rejectsEmailThatDiffersOnlyByCaseAndWhitespace() {
		userRepository.saveAndFlush(new User(
				"Maria Silva", "maria@example.com", "encoded-password", Instant.now()));

		assertThatThrownBy(() -> userRepository.saveAndFlush(new User(
				"Outra Maria", "  MARIA@EXAMPLE.COM  ", "another-password", Instant.now())))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void allowsOnlyOneConcurrentUserWithSameNormalizedEmail() throws Exception {
		int attemptCount = 8;
		var ready = new CountDownLatch(attemptCount);
		var start = new CountDownLatch(1);
		var executor = Executors.newFixedThreadPool(attemptCount);

		try {
			var futures = new ArrayList<java.util.concurrent.Future<Boolean>>(attemptCount);
			for (int index = 0; index < attemptCount; index++) {
				int attempt = index;
				futures.add(executor.submit(() -> {
					ready.countDown();
					if (!start.await(10, TimeUnit.SECONDS)) {
						throw new IllegalStateException("Concurrent inserts did not start in time");
					}
					try {
						userRepository.saveAndFlush(new User(
								"Concurrent User " + attempt,
								attempt % 2 == 0
										? "CONCURRENT@EXAMPLE.COM"
										: "  concurrent@example.com  ",
								"encoded-password-" + attempt,
								Instant.now()
						));
						return true;
					}
					catch (DataIntegrityViolationException exception) {
						return false;
					}
				}));
			}

			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();

			var results = new ArrayList<Boolean>(attemptCount);
			for (var future : futures) {
				results.add(future.get(15, TimeUnit.SECONDS));
			}

			assertThat(results).filteredOn(Boolean::booleanValue).hasSize(1);
			assertThat(userRepository.findByEmail("concurrent@example.com")).isPresent();
			assertThat(userRepository.count()).isEqualTo(1);
		}
		finally {
			start.countDown();
			executor.shutdownNow();
		}
	}
}
