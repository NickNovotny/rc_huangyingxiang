package com.notification.client;

import com.notification.config.HttpClientConfig;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * Registry that holds per-business-type RestTemplate clients.
 * Each business type gets its own client with independent timeout config.
 * Falls back to a common client when no specific config is defined.
 */
@Component
public class HttpClientRegistry {

    private final HttpClientConfig config;
    private final RestTemplate commonClient;
    private final Map<String, RestTemplate> clientCache = new HashMap<>();

    public HttpClientRegistry(HttpClientConfig config) {
        this.config = config;
        this.commonClient = config.commonHttpClient();
    }

    public RestTemplate getClient(String businessType) {
        if (businessType == null) return commonClient;
        return clientCache.computeIfAbsent(businessType,
            type -> config.getClientForBusinessType(type));
    }
}
