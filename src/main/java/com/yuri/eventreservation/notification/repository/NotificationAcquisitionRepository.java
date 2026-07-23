package com.yuri.eventreservation.notification.repository;

import java.util.Optional;
import java.util.UUID;

public interface NotificationAcquisitionRepository {

	Optional<AcquiredNotification> acquireForProcessing(UUID notificationId);
}
