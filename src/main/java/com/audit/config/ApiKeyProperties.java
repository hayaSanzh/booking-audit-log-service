package com.audit.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Configuration properties for API key authentication.
 */
@Data
@Component
@ConfigurationProperties(prefix = "audit.security")
public class ApiKeyProperties {

    /**
     * Whether API key authentication is enabled.
     */
    private boolean enabled = true;

    /**
     * Header name for API key.
     */
    private String headerName = "X-API-Key";

    /**
     * List of valid API keys.
     */
    private List<String> apiKeys = List.of();

    /**
     * Paths that don't require authentication.
     */
    private List<String> publicPaths = List.of(
            "/actuator/health",
            "/actuator/info",
            "/swagger-ui/**",
            "/v3/api-docs/**",
            "/api-docs/**"
    );
}
