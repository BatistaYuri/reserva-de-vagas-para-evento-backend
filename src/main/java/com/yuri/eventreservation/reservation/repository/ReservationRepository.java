package com.yuri.eventreservation.reservation.repository;
import java.util.Optional;
import java.util.UUID;
import com.yuri.eventreservation.reservation.model.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

	Optional<Reservation> findByIdAndUserId(UUID id, UUID userId);
}
