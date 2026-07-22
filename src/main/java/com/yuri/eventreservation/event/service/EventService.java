package com.yuri.eventreservation.event.service;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.UUID;
import com.yuri.eventreservation.event.cache.EventCatalogCache;
import com.yuri.eventreservation.event.dto.EventListItemResponse;
import com.yuri.eventreservation.event.exception.EventNotFoundException;
import com.yuri.eventreservation.event.model.Event;
import com.yuri.eventreservation.event.repository.EventRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EventService {

	private final EventRepository eventRepository;

	public EventService(EventRepository eventRepository) {
		this.eventRepository = eventRepository;
	}

	@Cacheable(cacheNames = EventCatalogCache.NAME, key = "T(com.yuri.eventreservation.event.cache.EventCatalogCache).KEY")
	public List<EventListItemResponse> listEvents() {
		return eventRepository.findAllByOrderByStartsAtAsc().stream()
				.map(EventListItemResponse::from)
				.collect(Collectors.toCollection(ArrayList::new));
	}

	public Event getEvent(UUID eventId) {
		return eventRepository.findById(eventId).orElseThrow(() -> new EventNotFoundException(eventId));
	}
}
