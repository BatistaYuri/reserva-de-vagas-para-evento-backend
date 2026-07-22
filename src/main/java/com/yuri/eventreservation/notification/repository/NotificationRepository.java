package com.yuri.eventreservation.notification.repository;
import java.util.UUID;
import com.yuri.eventreservation.notification.model.Notification;
import com.yuri.eventreservation.notification.model.NotificationStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
	List<Notification> findByStatusOrderByCreatedAtAsc(NotificationStatus status, Pageable pageable);
}
