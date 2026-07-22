package com.yuri.eventreservation.event.service;
import java.util.UUID;
import com.yuri.eventreservation.event.repository.EventCapacityRepository;
import com.yuri.eventreservation.event.repository.EventRepository;
import org.springframework.stereotype.Service;

@Service
class DatabaseEventCapacityService implements EventCapacityService {

	private final EventRepository eventRepository;
	private final EventCapacityRepository eventCapacityRepository;

	DatabaseEventCapacityService(
			EventRepository eventRepository,
			EventCapacityRepository eventCapacityRepository) {
		this.eventRepository = eventRepository;
		this.eventCapacityRepository = eventCapacityRepository;
	}

	@Override
	public EventCapacityResult reserveSpot(UUID eventId) {
		var soldOut = eventCapacityRepository.incrementReservedCountIfAvailable(eventId);
		if (soldOut.isPresent()) {
			return soldOut.get()
					? EventCapacityResult.RESERVED_AND_SOLD_OUT
					: EventCapacityResult.RESERVED;
		}

		return eventRepository.existsById(eventId)
				? EventCapacityResult.EVENT_FULL
				: EventCapacityResult.EVENT_NOT_FOUND;
	}
}
