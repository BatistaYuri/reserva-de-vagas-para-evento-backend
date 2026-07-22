package com.yuri.eventreservation.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import com.yuri.eventreservation.database.PostgreSQLIntegrationTest;
import com.yuri.eventreservation.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
class LoginHttpIntegrationTest extends PostgreSQLIntegrationTest {

	private static final String PASSWORD = "secure-password-123";

	@LocalServerPort
	private int port;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private JwtDecoder jwtDecoder;
	@Autowired
	private ObjectMapper objectMapper;
	private final HttpClient httpClient = HttpClient.newHttpClient();

	@BeforeEach
	@AfterEach
	void deleteUsers() {
		userRepository.deleteAll();
	}

	@Test
	void logsInWithNormalizedEmailAndReturnsValidAccessToken(CapturedOutput output) throws Exception {
		assertThat(post("/register", registerBody()).statusCode()).isEqualTo(201);

		HttpResponse<String> response = post("/login", """
				{"email":"  MARIA@EXAMPLE.COM  ","password":"%s"}
				""".formatted(PASSWORD));

		assertThat(response.statusCode()).isEqualTo(200);
		JsonNode json = objectMapper.readTree(response.body());
		String accessToken = json.required("accessToken").asText();
		assertThat(json.required("tokenType").asText()).isEqualTo("Bearer");
		assertThat(json.required("expiresIn").asLong()).isEqualTo(28_800);

		var user = userRepository.findByEmail("maria@example.com").orElseThrow();
		var jwt = jwtDecoder.decode(accessToken);
		assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
		assertThat(jwt.getIssuer().toString()).isEqualTo("https://event-reservation-api.test");
		assertThat(jwt.getIssuedAt()).isNotNull();
		assertThat(jwt.getExpiresAt()).isAfter(jwt.getIssuedAt());
		assertThat(response.body()).doesNotContain(PASSWORD, user.getPasswordHash());
		assertThat(output.getAll()).doesNotContain(PASSWORD, user.getPasswordHash(), accessToken);
	}

	@Test
	void returnsSameUnauthorizedResponseForUnknownEmailAndWrongPassword() throws Exception {
		assertThat(post("/register", registerBody()).statusCode()).isEqualTo(201);

		HttpResponse<String> wrongPassword = post("/login", """
				{"email":"maria@example.com","password":"wrong-password"}
				""");
		HttpResponse<String> unknownEmail = post("/login", """
				{"email":"unknown@example.com","password":"wrong-password"}
				""");

		assertThat(wrongPassword.statusCode()).isEqualTo(401);
		assertThat(unknownEmail.statusCode()).isEqualTo(401);
		assertThat(wrongPassword.body()).isEqualTo(unknownEmail.body()).isEmpty();
	}

	@Test
	void validatesLoginWithoutLoggingPassword(CapturedOutput output) throws Exception {
		HttpResponse<String> response = post("/login", """
				{"email":"invalid","password":"validation-secret"}
				""");

		assertThat(response.statusCode()).isEqualTo(400);
		assertThat(output.getAll()).doesNotContain("validation-secret");
	}

	private String registerBody() {
		return """
				{"name":"Maria Silva","email":"maria@example.com","password":"%s"}
				""".formatted(PASSWORD);
	}

	private HttpResponse<String> post(String path, String body) throws IOException, InterruptedException {
		var request = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + "/api/v1/auth" + path))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body))
				.build();
		return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	}
}
