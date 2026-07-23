package com.yuri.eventreservation.auth.config;

import java.util.Map;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;

import com.yuri.eventreservation.ratelimit.RateLimitFilter;

@Configuration
@Profile("api | default")
public class SecurityConfiguration {

	private static final String[] PUBLIC_POST_ROUTES = {
			"/api/v1/auth/register",
			"/api/v1/auth/login"
	};
	private static final String[] PUBLIC_GET_ROUTES = {
			"/api/v1/events",
			"/api/v1/events/**",
			"/api/v1/health"
	};

	@Bean
	PasswordEncoder passwordEncoder() {
		PasswordEncoder pbkdf2 = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
		return new DelegatingPasswordEncoder("pbkdf2", Map.of("pbkdf2", pbkdf2));
	}

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, RateLimitFilter rateLimitFilter) throws Exception {
		configureStatelessApi(http);
		configureAuthorization(http);
		configureJwt(http);
		http.addFilterAfter(rateLimitFilter, BearerTokenAuthenticationFilter.class);

		return http.build();
	}

	private void configureStatelessApi(HttpSecurity http) throws Exception {
		http
				.csrf(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session
						.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.exceptionHandling(exceptions -> exceptions
						.authenticationEntryPoint(this::sendUnauthorized));
	}

	private void configureAuthorization(HttpSecurity http) throws Exception {
		http.authorizeHttpRequests(authorize -> authorize
						.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
						.requestMatchers(HttpMethod.POST, PUBLIC_POST_ROUTES).permitAll()
						.requestMatchers(HttpMethod.GET, PUBLIC_GET_ROUTES).permitAll()
						.requestMatchers("/error").permitAll()
						.anyRequest().authenticated());
	}

	private void configureJwt(HttpSecurity http) throws Exception {
		http.oauth2ResourceServer(oauth2 -> oauth2
				.jwt(Customizer.withDefaults())
				.authenticationEntryPoint(this::sendUnauthorized));
	}

	private void sendUnauthorized(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException exception) {
		response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
	}
}
