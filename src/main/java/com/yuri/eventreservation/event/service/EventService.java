package com.yuri.eventreservation.event.service;
import java.util.List;
import java.util.UUID;
import com.yuri.eventreservation.event.exception.EventNotFoundException;
import com.yuri.eventreservation.event.model.Event;
import com.yuri.eventreservation.event.repository.EventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EventService {

	private final EventRepository eventRepository;

	public EventService(EventRepository eventRepository) {
		this.eventRepository = eventRepository;
	}

	public List<Event> listEvents() {
		return eventRepository.findAllByOrderByStartsAtAsc();
	}

	public Event getEvent(UUID eventId) {
		return eventRepository.findById(eventId).orElseThrow(() -> new EventNotFoundException(eventId));
	}
}
