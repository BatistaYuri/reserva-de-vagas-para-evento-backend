package com.yuri.eventreservation.user.service;

import java.util.UUID;

import com.yuri.eventreservation.user.exception.UserNotFoundException;
import com.yuri.eventreservation.user.model.User;
import com.yuri.eventreservation.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class DatabaseUserProfileService implements UserProfileService {

	private final UserRepository userRepository;

	DatabaseUserProfileService(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public UserProfile get(UUID userId) {
		return userRepository.findById(userId)
				.map(DatabaseUserProfileService::toProfile)
				.orElseThrow(() -> new UserNotFoundException(userId));
	}

	private static UserProfile toProfile(User user) {
		return new UserProfile(user.getName(), user.getEmail());
	}
}
