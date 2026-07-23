package com.yuri.eventreservation.reservation.repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.yuri.eventreservation.reservation.dto.ReservationDetailsResult;
import com.yuri.eventreservation.reservation.model.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

	@Query("""
			SELECT new com.yuri.eventreservation.reservation.dto.ReservationDetailsResult(
				r.id, r.eventId, e.name, e.startsAt, e.location, r.status, r.createdAt)
			FROM Reservation r
			JOIN Event e ON e.id = r.eventId
			WHERE r.id = :reservationId
			  AND r.userId = :userId
			""")
	Optional<ReservationDetailsResult> findDetailsByIdAndUserId(
			@Param("reservationId") UUID reservationId,
			@Param("userId") UUID userId);

	@Query("""
			SELECT new com.yuri.eventreservation.reservation.dto.ReservationDetailsResult(
				r.id, r.eventId, e.name, e.startsAt, e.location, r.status, r.createdAt)
			FROM Reservation r
			JOIN Event e ON e.id = r.eventId
			WHERE r.userId = :userId
			ORDER BY r.createdAt DESC
			""")
	List<ReservationDetailsResult> findAllDetailsByUserId(@Param("userId") UUID userId);
}
