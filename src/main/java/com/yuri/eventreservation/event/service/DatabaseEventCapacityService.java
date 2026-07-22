package com.yuri.eventreservation.event.service;
import java.util.UUID;
import com.yuri.eventreservation.event.repository.EventRepository;
import org.springframework.stereotype.Service;

@Service
class DatabaseEventCapacityService implements EventCapacityService {

	private final EventRepository eventRepository;

	DatabaseEventCapacityService(EventRepository eventRepository) {
		this.eventRepository = eventRepository;
	}

	@Override
	public EventCapacityResult reserveSpot(UUID eventId) {
		if (eventRepository.incrementReservedCountIfAvailable(eventId) == 1) {
			return EventCapacityResult.RESERVED;
		}

		return eventRepository.existsById(eventId)
				? EventCapacityResult.EVENT_FULL
				: EventCapacityResult.EVENT_NOT_FOUND;
	}
}
