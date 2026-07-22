package com.yuri.eventreservation.event.repository;
import java.util.List;
import java.util.UUID;
import com.yuri.eventreservation.event.model.Event;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<Event, UUID> {
	List<Event> findAllByOrderByStartsAtAsc();
}
