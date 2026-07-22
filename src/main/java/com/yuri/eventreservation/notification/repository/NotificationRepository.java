package com.yuri.eventreservation.notification.repository;
import java.util.UUID;
import com.yuri.eventreservation.notification.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
}
