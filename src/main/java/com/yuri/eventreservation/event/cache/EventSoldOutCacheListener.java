package com.yuri.eventreservation.event.cache;

import com.yuri.eventreservation.event.service.EventSoldOutEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Profile("api | default")
class EventSoldOutCacheListener {

	private final EventCatalogCacheEvictor cacheEvictor;

	EventSoldOutCacheListener(EventCatalogCacheEvictor cacheEvictor) {
		this.cacheEvictor = cacheEvictor;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onEventSoldOut(EventSoldOutEvent event) {
		cacheEvictor.evict();
	}
}
