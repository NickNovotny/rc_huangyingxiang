package com.notification.controller;

import com.notification.entity.DeliveryTask;
import com.notification.repository.DeliveryTaskRepository;
import com.notification.service.DeliveryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notify")
public class NotificationController {

    private final DeliveryService deliveryService;
    private final DeliveryTaskRepository repository;

    public NotificationController(DeliveryService deliveryService, DeliveryTaskRepository repository) {
        this.deliveryService = deliveryService;
        this.repository = repository;
    }

    /**
     * Submit a notification delivery task.
     */
    @PostMapping("/submit")
    public ResponseEntity<Map<String, Object>> submit(@Valid @RequestBody SubmitRequest req) {
        DeliveryTask task = new DeliveryTask();
        task.setBusinessType(req.businessType != null ? req.businessType : "common");
        task.setUrl(req.url);
        task.setMethod(req.method != null ? req.method : "POST");
        task.setHeaders(req.headers);
        task.setBody(req.body);
        task.setMaxAttempts(req.maxAttempts);

        DeliveryTask saved = deliveryService.submit(task);

        Map<String, Object> result = new HashMap<>();
        result.put("id", saved.getId());
        result.put("status", saved.getStatus());
        return ResponseEntity.ok(result);
    }

    /**
     * Query task status.
     */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status(@RequestParam Long id) {
        DeliveryTask task = repository.findById(id).orElse(null);
        if (task == null) {
            return ResponseEntity.notFound().build();
        }
        Map<String, Object> result = new HashMap<>();
        result.put("id", task.getId());
        result.put("status", task.getStatus());
        result.put("businessType", task.getBusinessType());
        result.put("retryCount", task.getRetryCount());
        result.put("errorMessage", task.getErrorMessage());
        result.put("responseStatusCode", task.getResponseStatusCode());
        result.put("createdAt", task.getCreatedAt());
        result.put("updatedAt", task.getUpdatedAt());
        return ResponseEntity.ok(result);
    }

    /**
     * Dashboard: task counts by status.
     */
    @GetMapping("/dashboard")
    public ResponseEntity<Map<String, Object>> dashboard() {
        Map<String, Object> result = new HashMap<>();
        result.put("pending", repository.countByStatus("PENDING"));
        result.put("in_progress", repository.countByStatus("IN_PROGRESS"));
        result.put("success", repository.countByStatus("SUCCESS"));
        result.put("failed", repository.countByStatus("FAILED"));
        return ResponseEntity.ok(result);
    }

    public static class SubmitRequest {
        @NotBlank(message = "url is required")
        private String url;

        @Pattern(regexp = "GET|POST|PUT|PATCH|DELETE", message = "method must be GET/POST/PUT/PATCH/DELETE")
        private String method;

        private String businessType;
        private String headers;
        private String body;
        private Integer maxAttempts;

        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }
        public String getMethod() { return method; }
        public void setMethod(String method) { this.method = method; }
        public String getBusinessType() { return businessType; }
        public void setBusinessType(String businessType) { this.businessType = businessType; }
        public String getHeaders() { return headers; }
        public void setHeaders(String headers) { this.headers = headers; }
        public String getBody() { return body; }
        public void setBody(String body) { this.body = body; }
        public Integer getMaxAttempts() { return maxAttempts; }
        public void setMaxAttempts(Integer maxAttempts) { this.maxAttempts = maxAttempts; }
    }
}
