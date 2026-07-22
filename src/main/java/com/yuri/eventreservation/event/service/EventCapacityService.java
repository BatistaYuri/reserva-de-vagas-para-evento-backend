package com.yuri.eventreservation.event.service;
import java.util.UUID;

public interface EventCapacityService {
	EventCapacityResult reserveSpot(UUID eventId);
}
