package com.yuri.eventreservation.event.dto;

import java.time.Instant;
import java.util.UUID;
import com.yuri.eventreservation.event.model.Event;

public record EventResponse(
		UUID id,
		String name,
		Instant startsAt,
		String location,
		int capacity,
		int availableSpots) {

	public static EventResponse from(Event event) {
		return new EventResponse(
				event.getId(),
				event.getName(),
				event.getStartsAt(),
				event.getLocation(),
				event.getCapacity(),
				event.getAvailableSpots());
	}
}
