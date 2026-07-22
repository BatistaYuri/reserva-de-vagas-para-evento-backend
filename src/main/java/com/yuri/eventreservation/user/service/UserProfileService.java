package com.yuri.eventreservation.user.service;

import java.util.UUID;

public interface UserProfileService {

	UserProfile get(UUID userId);
}
