package com.notification.scheduler;

import com.notification.service.DeliveryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled tasks for retrying failed deliveries.
 * Interval is configurable via notification.retry.retry-scan-interval in application.yml.
 */
@Component
public class RetryScheduler {

    private static final Logger log = LoggerFactory.getLogger(RetryScheduler.class);

    private final DeliveryService deliveryService;

    public RetryScheduler(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @Scheduled(fixedRateString = "${notification.retry.retry-scan-interval:30}", timeUnit = java.util.concurrent.TimeUnit.SECONDS)
    public void scheduledRetry() {
        try {
            deliveryService.retryFailedTasks();
        } catch (Exception e) {
            log.error("Retry scheduler error", e);
        }
    }
}
