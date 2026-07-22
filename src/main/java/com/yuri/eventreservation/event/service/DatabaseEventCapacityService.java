package com.yuri.eventreservation.event.service;
import java.util.UUID;
import com.yuri.eventreservation.event.repository.EventCapacityRepository;
import com.yuri.eventreservation.event.repository.EventRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

@Service
class DatabaseEventCapacityService implements EventCapacityService {

	private final EventRepository eventRepository;
	private final EventCapacityRepository eventCapacityRepository;
	private final ApplicationEventPublisher eventPublisher;

	DatabaseEventCapacityService(
			EventRepository eventRepository,
			EventCapacityRepository eventCapacityRepository,
			ApplicationEventPublisher eventPublisher) {
		this.eventRepository = eventRepository;
		this.eventCapacityRepository = eventCapacityRepository;
		this.eventPublisher = eventPublisher;
	}

	@Override
	public EventCapacityResult reserveSpot(UUID eventId) {
		var soldOut = eventCapacityRepository.incrementReservedCountIfAvailable(eventId);
		if (soldOut.isPresent()) {
			if (soldOut.get()) {
				eventPublisher.publishEvent(new EventSoldOutEvent(eventId));
				return EventCapacityResult.RESERVED_AND_SOLD_OUT;
			}
			return EventCapacityResult.RESERVED;
		}

		return eventRepository.existsById(eventId)
				? EventCapacityResult.EVENT_FULL
				: EventCapacityResult.EVENT_NOT_FOUND;
	}
}
