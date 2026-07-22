package com.yuri.eventreservation.auth.controller;

import com.yuri.eventreservation.auth.dto.RegisterUserRequest;
import com.yuri.eventreservation.auth.dto.LoginRequest;
import com.yuri.eventreservation.auth.dto.LoginResponse;
import com.yuri.eventreservation.auth.dto.UserResponse;
import com.yuri.eventreservation.auth.dto.UserResult;
import com.yuri.eventreservation.auth.exception.InvalidCredentialsException;
import com.yuri.eventreservation.auth.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api | default")
@RequestMapping("/api/v1/auth")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	@PostMapping("/register")
	public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterUserRequest request) {
		UserResult result = authService.register(request.name(), request.email(), request.password());
		return ResponseEntity.status(HttpStatus.CREATED).body(UserResponse.from(result));
	}

	@PostMapping("/login")
	public LoginResponse login(@Valid @RequestBody LoginRequest request) {
		return LoginResponse.from(authService.login(request.email(), request.password()));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ResponseEntity<Void> handleInvalidAuthRequest() {
		return ResponseEntity.badRequest().build();
	}

	@ExceptionHandler(InvalidCredentialsException.class)
	ResponseEntity<Void> handleInvalidCredentials() {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
	}
}
