package com.yuri.eventreservation.auth.service;

import java.time.Instant;
import java.util.Optional;

import com.yuri.eventreservation.auth.dto.UserResult;
import com.yuri.eventreservation.auth.dto.TokenResult;
import com.yuri.eventreservation.auth.exception.EmailAlreadyRegisteredException;
import com.yuri.eventreservation.auth.exception.InvalidCredentialsException;
import com.yuri.eventreservation.user.model.User;
import com.yuri.eventreservation.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("api | default")
public class AuthService {

	private static final String EMAIL_UNIQUE_CONSTRAINT = "uq_users_email";
	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtService jwtService;
	private final String dummyPasswordHash;

	public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.jwtService = jwtService;
		this.dummyPasswordHash = passwordEncoder.encode("dummy-password-for-timing-equalization");
	}

	@Transactional(readOnly = true)
	public TokenResult login(String email, String password) {
		Optional<User> user = userRepository.findByEmail(User.normalizeEmail(email));
		String passwordHash = user.map(User::getPasswordHash).orElse(dummyPasswordHash);
		boolean passwordMatches = passwordEncoder.matches(password, passwordHash);
		if (user.isEmpty() || !passwordMatches) {
			throw new InvalidCredentialsException();
		}
		return jwtService.issue(user.orElseThrow().getId());
	}

	@Transactional
	public UserResult register(String name, String email, String password) {
		User user = new User(
				name,
				email,
				passwordEncoder.encode(password),
				Instant.now());

		try {
			return UserResult.from(userRepository.saveAndFlush(user));
		}
		catch (DataIntegrityViolationException exception) {
			if (causedByConstraint(exception, EMAIL_UNIQUE_CONSTRAINT)) {
				throw new EmailAlreadyRegisteredException();
			}
			throw exception;
		}
	}

	private boolean causedByConstraint(Throwable exception, String constraintName) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause.getMessage() != null && cause.getMessage().contains(constraintName)) {
				return true;
			}
		}
		return false;
	}
}
