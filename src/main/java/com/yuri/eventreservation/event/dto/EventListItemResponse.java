package com.yuri.eventreservation.event.dto;

import java.time.Instant;
import java.util.UUID;
import com.yuri.eventreservation.event.model.Event;

public record EventListItemResponse(
		UUID id,
		String name,
		Instant startsAt,
		String location,
		boolean available) {

	public static EventListItemResponse from(Event event) {
		return new EventListItemResponse(
				event.getId(),
				event.getName(),
				event.getStartsAt(),
				event.getLocation(),
				event.isAvailable());
	}
}
