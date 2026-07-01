package com.notification.repository;

import com.notification.entity.DeliveryTask;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface DeliveryTaskRepository extends JpaRepository<DeliveryTask, Long> {

    // Find failed tasks that are ready for retry
    @Query("SELECT t FROM DeliveryTask t WHERE t.status = 'FAILED' AND t.retryCount < t.maxAttempts AND t.nextRetryAt <= :now")
    List<DeliveryTask> findReadyForRetry(LocalDateTime now);

    // Find pending tasks to push to queue
    @Query("SELECT t FROM DeliveryTask t WHERE t.status = 'PENDING' ORDER BY t.createdAt ASC LIMIT :limit")
    List<DeliveryTask> findPendingLimit(int limit);

    // Count by status
    long countByStatus(String status);
}
