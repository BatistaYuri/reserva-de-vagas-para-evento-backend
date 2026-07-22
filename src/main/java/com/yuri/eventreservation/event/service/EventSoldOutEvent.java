package com.yuri.eventreservation.event.service;

import java.util.UUID;

public record EventSoldOutEvent(UUID eventId) {
}
