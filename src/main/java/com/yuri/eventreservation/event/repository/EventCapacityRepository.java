package com.yuri.eventreservation.event.repository;

import java.util.Optional;
import java.util.UUID;

public interface EventCapacityRepository {
	Optional<Boolean> incrementReservedCountIfAvailable(UUID eventId);
}
