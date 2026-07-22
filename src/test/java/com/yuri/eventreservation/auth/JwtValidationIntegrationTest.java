package com.yuri.eventreservation.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.yuri.eventreservation.auth.service.JwtService;
import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@SpringBootTest
class JwtValidationIntegrationTest extends PostgreSQLIntegrationTest {

	private static final String VALID_SECRET = "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=";
	private static final String OTHER_SECRET = "OTg3NjU0MzIxMDk4NzY1NDMyMTA5ODc2NTQzMjEwOTg=";

	@Autowired
	private JwtService jwtService;
	@Autowired
	private JwtDecoder jwtDecoder;

	@Test
	void validatesTokenIssuedForUserUuid() {
		UUID userId = UUID.randomUUID();

		var jwt = jwtDecoder.decode(jwtService.issue(userId).accessToken());

		assertThat(jwt.getSubject()).isEqualTo(userId.toString());
		assertThat(jwt.getIssuer().toString()).isEqualTo("https://event-reservation-api.test");
	}

	@Test
	void rejectsTokenWithInvalidSignature() {
		String token = token(OTHER_SECRET, "https://event-reservation-api.test", UUID.randomUUID().toString(),
				Instant.now(), Instant.now().plusSeconds(900));

		assertThatThrownBy(() -> jwtDecoder.decode(token)).isInstanceOf(JwtException.class);
	}

	@Test
	void rejectsTokenWithInvalidIssuer() {
		String token = token(VALID_SECRET, "https://another-issuer.test", UUID.randomUUID().toString(),
				Instant.now(), Instant.now().plusSeconds(900));

		assertThatThrownBy(() -> jwtDecoder.decode(token)).isInstanceOf(JwtException.class);
	}

	@Test
	void rejectsExpiredToken() {
		String token = token(VALID_SECRET, "https://event-reservation-api.test", UUID.randomUUID().toString(),
				Instant.now().minusSeconds(7200), Instant.now().minusSeconds(3600));

		assertThatThrownBy(() -> jwtDecoder.decode(token)).isInstanceOf(JwtException.class);
	}

	@Test
	void rejectsTokenWhoseSubjectIsNotAUserUuid() {
		String token = token(VALID_SECRET, "https://event-reservation-api.test", "not-a-uuid",
				Instant.now(), Instant.now().plusSeconds(900));

		assertThatThrownBy(() -> jwtDecoder.decode(token)).isInstanceOf(JwtException.class);
	}

	private String token(String encodedSecret, String issuer, String subject, Instant issuedAt, Instant expiresAt) {
		SecretKey key = new SecretKeySpec(Base64.getDecoder().decode(encodedSecret), "HmacSHA256");
		JwtEncoder encoder = NimbusJwtEncoder.withSecretKey(key)
				.algorithm(MacAlgorithm.HS256)
				.build();
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(issuer)
				.subject(subject)
				.issuedAt(issuedAt)
				.expiresAt(expiresAt)
				.build();
		JwsHeader headers = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
		return encoder.encode(JwtEncoderParameters.from(headers, claims)).getTokenValue();
	}
}
