package com.yuri.eventreservation.event.repository;
import java.util.List;
import java.util.UUID;
import com.yuri.eventreservation.event.model.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRepository extends JpaRepository<Event, UUID> {
	List<Event> findAllByOrderByStartsAtAsc();

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			UPDATE events
			SET reserved_count = reserved_count + 1
			WHERE id = :eventId
			  AND reserved_count < capacity
			""", nativeQuery = true)
	int incrementReservedCountIfAvailable(@Param("eventId") UUID eventId);
}
