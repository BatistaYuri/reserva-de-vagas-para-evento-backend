package com.yuri.eventreservation.event.controller;
import java.util.List;
import java.util.UUID;
import com.yuri.eventreservation.event.dto.EventListItemResponse;
import com.yuri.eventreservation.event.dto.EventResponse;
import com.yuri.eventreservation.event.service.EventService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api | default")
@RequestMapping("/api/v1/events")
public class EventController {

	private final EventService eventService;

	public EventController(EventService eventService) {
		this.eventService = eventService;
	}

	@GetMapping
	public List<EventListItemResponse> listEvents() {
		return eventService.listEvents().stream().map(EventListItemResponse::from).toList();
	}

	@GetMapping("/{eventId}")
	public EventResponse getEvent(@PathVariable UUID eventId) {
		return EventResponse.from(eventService.getEvent(eventId));
	}
}
