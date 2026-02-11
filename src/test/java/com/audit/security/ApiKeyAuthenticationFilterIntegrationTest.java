package com.audit.security;

import com.audit.entity.AuditEvent;
import com.audit.repository.AuditEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for API Key authentication.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ApiKeyAuthenticationFilterIntegrationTest {

    private static final String VALID_API_KEY = "test-api-key-12345";
    private static final String INVALID_API_KEY = "invalid-key-99999";

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private AuditEventRepository repository;

    private String baseUrl;

    @BeforeEach
    void setUp() {
        baseUrl = "http://localhost:" + port;
        repository.deleteAll();
    }

    private HttpHeaders createHeadersWithApiKey(String apiKey) {
        HttpHeaders headers = new HttpHeaders();
        if (apiKey != null) {
            headers.set("X-API-Key", apiKey);
        }
        return headers;
    }

    private AuditEvent createTestEvent() {
        AuditEvent event = AuditEvent.builder()
                .eventId(UUID.randomUUID())
                .service("test-service")
                .action("TEST_ACTION")
                .entityType("TestEntity")
                .entityId("TEST-001")
                .actorUserId(UUID.randomUUID())
                .occurredAt(Instant.now())
                .payload(Map.of("test", true))
                .build();
        return repository.save(event);
    }

    @Nested
    @DisplayName("Protected endpoints - /api/v1/audit-events")
    class ProtectedEndpointsTests {

        @Test
        @DisplayName("should return 401 when API key is missing")
        void shouldReturn401WhenApiKeyMissing() {
            ResponseEntity<String> response = restTemplate.getForEntity(
                    baseUrl + "/api/v1/audit-events",
                    String.class
            );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
            assertThat(response.getBody()).contains("API key is required");
            assertThat(response.getBody()).contains("UNAUTHORIZED");
        }

        @Test
        @DisplayName("should return 403 when API key is invalid")
        void shouldReturn403WhenApiKeyInvalid() {
            HttpHeaders headers = createHeadersWithApiKey(INVALID_API_KEY);
            HttpEntity<Void> entity = new HttpEntity<>(headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    baseUrl + "/api/v1/audit-events",
                    HttpMethod.GET,
                    entity,
                    String.class
            );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(response.getBody()).contains("Invalid API key");
            assertThat(response.getBody()).contains("FORBIDDEN");
        }

        @Test
        @DisplayName("should return 200 when API key is valid")
        void shouldReturn200WhenApiKeyValid() {
            HttpHeaders headers = createHeadersWithApiKey(VALID_API_KEY);
            HttpEntity<Void> entity = new HttpEntity<>(headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    baseUrl + "/api/v1/audit-events",
                    HttpMethod.GET,
                    entity,
                    String.class
            );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @DisplayName("should allow access with second valid API key")
        void shouldAllowAccessWithSecondApiKey() {
            HttpHeaders headers = createHeadersWithApiKey("another-test-key-67890");
            HttpEntity<Void> entity = new HttpEntity<>(headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    baseUrl + "/api/v1/audit-events",
                    HttpMethod.GET,
                    entity,
                    String.class
            );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }
    }

    @Nested
    @DisplayName("Protected endpoint - GET by ID")
    class GetByIdProtectionTests {

        @Test
        @DisplayName("should return 401 when getting event by ID without API key")
        void shouldReturn401WhenGettingByIdWithoutKey() {
            AuditEvent event = createTestEvent();

            ResponseEntity<String> response = restTemplate.getForEntity(
                    baseUrl + "/api/v1/audit-events/" + event.getId(),
                    String.class
            );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        @DisplayName("should return event when getting by ID with valid API key")
        void shouldReturnEventWhenGettingByIdWithValidKey() {
            AuditEvent event = createTestEvent();

            HttpHeaders headers = createHeadersWithApiKey(VALID_API_KEY);
            HttpEntity<Void> entity = new HttpEntity<>(headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    baseUrl + "/api/v1/audit-events/" + event.getId(),
                    HttpMethod.GET,
                    entity,
                    String.class
            );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).contains(event.getEventId().toString());
        }
    }

    @Nested
    @DisplayName("Public endpoints - should be accessible without API key")
    class PublicEndpointsTests {

        @Test
        @DisplayName("should allow access to /actuator/health without API key")
        void shouldAllowAccessToHealthWithoutApiKey() {
            ResponseEntity<String> response = restTemplate.getForEntity(
                    baseUrl + "/actuator/health",
                    String.class
            );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @DisplayName("should allow access to Swagger UI without API key")
        void shouldAllowAccessToSwaggerWithoutApiKey() {
            ResponseEntity<String> response = restTemplate.getForEntity(
                    baseUrl + "/swagger-ui/index.html",
                    String.class
            );

            // Should either be OK or redirect, not 401/403
            assertThat(response.getStatusCode().value()).isLessThan(400);
        }
    }

    @Nested
    @DisplayName("Error response format")
    class ErrorResponseFormatTests {

        @Test
        @DisplayName("should return proper error format for 401")
        void shouldReturnProperErrorFormatFor401() {
            ResponseEntity<String> response = restTemplate.getForEntity(
                    baseUrl + "/api/v1/audit-events",
                    String.class
            );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
            assertThat(response.getBody()).contains("\"status\":401");
            assertThat(response.getBody()).contains("\"error\":\"UNAUTHORIZED\"");
            assertThat(response.getBody()).contains("\"message\":");
            assertThat(response.getBody()).contains("\"path\":");
            assertThat(response.getBody()).contains("\"timestamp\":");
        }

        @Test
        @DisplayName("should return proper error format for 403")
        void shouldReturnProperErrorFormatFor403() {
            HttpHeaders headers = createHeadersWithApiKey(INVALID_API_KEY);
            HttpEntity<Void> entity = new HttpEntity<>(headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    baseUrl + "/api/v1/audit-events",
                    HttpMethod.GET,
                    entity,
                    String.class
            );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(response.getBody()).contains("\"status\":403");
            assertThat(response.getBody()).contains("\"error\":\"FORBIDDEN\"");
        }
    }
}
