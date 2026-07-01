package com.notification.service;

import com.notification.client.HttpClientRegistry;
import com.notification.entity.DeliveryTask;
import com.notification.repository.DeliveryTaskRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.concurrent.Executor;

@Service
public class DeliveryService {

    private static final Logger log = LoggerFactory.getLogger(DeliveryService.class);

    private final DeliveryTaskRepository repository;
    private final HttpClientRegistry clientRegistry;
    private final Executor deliveryExecutor;

    @Value("${notification.retry.max-attempts:5}")
    private int defaultMaxAttempts;

    public DeliveryService(DeliveryTaskRepository repository,
                           HttpClientRegistry clientRegistry,
                           @Qualifier("deliveryExecutor") Executor deliveryExecutor) {
        this.repository = repository;
        this.clientRegistry = clientRegistry;
        this.deliveryExecutor = deliveryExecutor;
    }

    @Transactional
    public DeliveryTask submit(DeliveryTask task) {
        task.setStatus("PENDING");
        task.setRetryCount(0);
        task.setMaxAttempts(task.getMaxAttempts() != null ? task.getMaxAttempts() : defaultMaxAttempts);
        task.setNextRetryAt(null);
        task = repository.save(task);
        deliveryExecutor.execute(() -> deliver(task.getId()));
        return task;
    }

    public void deliver(Long taskId) {
        DeliveryTask task = repository.findById(taskId).orElse(null);
        if (task == null) return;

        task.setStatus("IN_PROGRESS");
        repository.save(task);

        RestTemplate client = clientRegistry.getClient(task.getBusinessType());

        try {
            ResponseEntity<String> response = sendRequest(client, task);
            int statusCode = response.getStatusCodeValue();

            if (statusCode >= 200 && statusCode < 300) {
                task.setStatus("SUCCESS");
                task.setResponseStatusCode(statusCode);
                repository.save(task);
            } else {
                scheduleRetry(task, "HTTP " + statusCode, statusCode);
            }
        } catch (ResourceAccessException e) {
            scheduleRetry(task, "timeout/connection error", null);
        } catch (RestClientException e) {
            scheduleRetry(task, e.getMessage(), null);
        } catch (Exception e) {
            log.error("Unexpected error delivering task {}", taskId, e);
            scheduleRetry(task, e.getMessage(), null);
        }
    }

    @Transactional
    public void retryFailedTasks() {
        var tasks = repository.findReadyForRetry(LocalDateTime.now());
        for (DeliveryTask task : tasks) {
            deliveryExecutor.execute(() -> deliver(task.getId()));
        }
    }

    private ResponseEntity<String> sendRequest(RestTemplate client, DeliveryTask task) {
        HttpMethod method = HttpMethod.valueOf(task.getMethod().toUpperCase());
        HttpHeaders headers = parseHeaders(task.getHeaders());
        HttpEntity<String> entity = new HttpEntity<>(task.getBody(), headers);
        return client.exchange(task.getUrl(), method, entity, String.class);
    }

    private HttpHeaders parseHeaders(String json) {
        HttpHeaders headers = new HttpHeaders();
        if (json == null || json.isBlank()) return headers;
        try {
            json = json.trim();
            if (json.startsWith("{") && json.endsWith("}")) {
                json = json.substring(1, json.length() - 1);
                for (String pair : json.split(",")) {
                    String[] kv = pair.trim().split(":", 2);
                    if (kv.length == 2) {
                        headers.add(kv[0].trim().replace("\"", ""), kv[1].trim().replace("\"", ""));
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Failed to parse headers: {}", json);
        }
        return headers;
    }

    private void scheduleRetry(DeliveryTask task, String errorMsg, Integer statusCode) {
        int nextRetry = task.getRetryCount() + 1;
        if (nextRetry >= task.getMaxAttempts()) {
            task.setStatus("FAILED");
            task.setErrorMessage(errorMsg);
            if (statusCode != null) task.setResponseStatusCode(statusCode);
            repository.save(task);
            log.warn("Task {} failed after {} attempts: {}", task.getId(), task.getMaxAttempts(), errorMsg);
        } else {
            int delaySeconds = Math.min(600, (int) (10 * Math.pow(3, task.getRetryCount())));
            task.setStatus("FAILED");
            task.setRetryCount(nextRetry);
            task.setErrorMessage(errorMsg);
            if (statusCode != null) task.setResponseStatusCode(statusCode);
            task.setNextRetryAt(LocalDateTime.now().plusSeconds(delaySeconds));
            repository.save(task);
            log.info("Task {} retry {}/{} in {}s: {}",
                task.getId(), nextRetry, task.getMaxAttempts(), delaySeconds, errorMsg);
        }
    }
}
