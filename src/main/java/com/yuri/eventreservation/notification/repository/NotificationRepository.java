package com.yuri.eventreservation.notification.repository;
import java.util.List;
import java.util.UUID;
import com.yuri.eventreservation.notification.model.Notification;
import com.yuri.eventreservation.notification.model.NotificationStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
	List<Notification> findByStatusOrderByCreatedAtAsc(NotificationStatus status, Pageable pageable);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			UPDATE notifications
			SET status = 'PROCESSING', locked_at = CURRENT_TIMESTAMP, last_error = NULL
			WHERE id = :notificationId AND status IN ('PENDING', 'RETRY')
			""", nativeQuery = true)
	int acquireForProcessing(@Param("notificationId") UUID notificationId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			UPDATE notifications
			SET status = 'SENT', sent_at = CURRENT_TIMESTAMP, locked_at = NULL, last_error = NULL
			WHERE id = :notificationId AND status = 'PROCESSING'
			""", nativeQuery = true)
	int markSent(@Param("notificationId") UUID notificationId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			UPDATE notifications
			SET status = 'FAILED', locked_at = NULL, last_error = :error
			WHERE id = :notificationId AND status = 'PROCESSING'
			""", nativeQuery = true)
	int markFailed(@Param("notificationId") UUID notificationId, @Param("error") String error);
}
