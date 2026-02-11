package com.audit.security;

import com.audit.config.ApiKeyProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Filter for API key authentication.
 * Validates X-API-Key header for protected endpoints.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private final ApiKeyProperties apiKeyProperties;
    private final ObjectMapper objectMapper;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String requestPath = request.getRequestURI();

        // Skip if security is disabled
        if (!apiKeyProperties.isEnabled()) {
            filterChain.doFilter(request, response);
            return;
        }

        // Skip public paths
        if (isPublicPath(requestPath)) {
            filterChain.doFilter(request, response);
            return;
        }

        // Validate API key
        String apiKey = request.getHeader(apiKeyProperties.getHeaderName());

        if (apiKey == null || apiKey.isBlank()) {
            log.warn("API key missing for request: {} {}", request.getMethod(), requestPath);
            sendUnauthorizedResponse(response, requestPath, "API key is required");
            return;
        }

        if (!isValidApiKey(apiKey)) {
            // Mask API key in logs for security
            String maskedKey = maskApiKey(apiKey);
            log.warn("Invalid API key for request: {} {} (key: {})", 
                    request.getMethod(), requestPath, maskedKey);
            sendForbiddenResponse(response, requestPath, "Invalid API key");
            return;
        }

        log.debug("API key validated for request: {} {}", request.getMethod(), requestPath);
        filterChain.doFilter(request, response);
    }

    private boolean isPublicPath(String requestPath) {
        return apiKeyProperties.getPublicPaths().stream()
                .anyMatch(pattern -> pathMatcher.match(pattern, requestPath));
    }

    private boolean isValidApiKey(String apiKey) {
        return apiKeyProperties.getApiKeys().contains(apiKey);
    }

    private String maskApiKey(String apiKey) {
        if (apiKey == null || apiKey.length() < 8) {
            return "***";
        }
        return apiKey.substring(0, 4) + "..." + apiKey.substring(apiKey.length() - 4);
    }

    private void sendUnauthorizedResponse(HttpServletResponse response, 
                                          String path, 
                                          String message) throws IOException {
        sendErrorResponse(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", path, message);
    }

    private void sendForbiddenResponse(HttpServletResponse response, 
                                       String path, 
                                       String message) throws IOException {
        sendErrorResponse(response, HttpStatus.FORBIDDEN, "FORBIDDEN", path, message);
    }

    private void sendErrorResponse(HttpServletResponse response,
                                   HttpStatus status,
                                   String error,
                                   String path,
                                   String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        Map<String, Object> errorBody = new LinkedHashMap<>();
        errorBody.put("status", status.value());
        errorBody.put("error", error);
        errorBody.put("message", message);
        errorBody.put("path", path);
        errorBody.put("timestamp", Instant.now().toString());

        response.getWriter().write(objectMapper.writeValueAsString(errorBody));
    }
}
