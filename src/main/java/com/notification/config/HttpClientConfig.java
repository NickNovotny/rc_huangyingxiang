package com.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Configuration
@ConfigurationProperties(prefix = "notification")
public class HttpClientConfig {

    private int connectTimeoutMs = 3000;
    private int readTimeoutMs = 5000;
    private Map<String, ClientProperties> clients = new HashMap<>();

    /**
     * Get RestTemplate for a specific business type.
     * Falls back to default client if no specific config exists.
     */
    @Bean("commonHttpClient")
    public RestTemplate commonHttpClient() {
        return createRestTemplate(connectTimeoutMs, readTimeoutMs);
    }

    public RestTemplate getClientForBusinessType(String businessType) {
        ClientProperties props = clients.get(businessType);
        if (props != null) {
            return createRestTemplate(props.getConnectTimeoutMs(), props.getReadTimeoutMs());
        }
        return createRestTemplate(connectTimeoutMs, readTimeoutMs);
    }

    private RestTemplate createRestTemplate(int connectTimeoutMs, int readTimeoutMs) {
        RestTemplate restTemplate = new RestTemplate();
        // Set connection and read timeouts via simple client factory
        restTemplate.setRequestFactory(new org.springframework.http.client.SimpleClientHttpRequestFactory() {
            @Override
            protected void prepareConnection(java.net.HttpURLConnection connection, String httpMethod) throws java.io.IOException {
                super.prepareConnection(connection, httpMethod);
                connection.setConnectTimeout(connectTimeoutMs);
                connection.setReadTimeout(readTimeoutMs);
            }
        });
        return restTemplate;
    }

    public int getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(int connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }
    public int getReadTimeoutMs() { return readTimeoutMs; }
    public void setReadTimeoutMs(int readTimeoutMs) { this.readTimeoutMs = readTimeoutMs; }
    public Map<String, ClientProperties> getClients() { return clients; }
    public void setClients(Map<String, ClientProperties> clients) { this.clients = clients; }

    public static class ClientProperties {
        private int connectTimeoutMs = 3000;
        private int readTimeoutMs = 5000;

        public int getConnectTimeoutMs() { return connectTimeoutMs; }
        public void setConnectTimeoutMs(int connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }
        public int getReadTimeoutMs() { return readTimeoutMs; }
        public void setReadTimeoutMs(int readTimeoutMs) { this.readTimeoutMs = readTimeoutMs; }
    }
}
