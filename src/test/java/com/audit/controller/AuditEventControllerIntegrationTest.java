package com.audit.controller;

import com.audit.dto.AuditEventResponse;
import com.audit.dto.PagedAuditEventResponse;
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
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for AuditEventController.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AuditEventControllerIntegrationTest {

    private static final String API_KEY = "test-api-key-12345";

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private AuditEventRepository repository;

    private String baseUrl;

    @BeforeEach
    void setUp() {
        baseUrl = "http://localhost:" + port + "/api/v1/audit-events";
        repository.deleteAll();
    }

    private HttpHeaders createHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-API-Key", API_KEY);
        return headers;
    }

    private <T> ResponseEntity<T> getWithApiKey(String url, Class<T> responseType) {
        HttpEntity<Void> entity = new HttpEntity<>(createHeaders());
        return restTemplate.exchange(url, HttpMethod.GET, entity, responseType);
    }

    private AuditEvent createTestEvent(String service, String action, String entityType, String entityId, UUID actorId, Instant occurredAt) {
        AuditEvent event = AuditEvent.builder()
                .eventId(UUID.randomUUID())
                .service(service)
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .actorUserId(actorId)
                .occurredAt(occurredAt)
                .payload(Map.of("test", true))
                .build();
        return repository.save(event);
    }

    @Nested
    @DisplayName("GET /api/v1/audit-events")
    class SearchEventsTests {

        @Test
        @DisplayName("should return empty page when no events exist")
        void shouldReturnEmptyPageWhenNoEvents() {
            ResponseEntity<PagedAuditEventResponse> response = getWithApiKey(
                    baseUrl, PagedAuditEventResponse.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getContent()).isEmpty();
            assertThat(response.getBody().getTotalElements()).isZero();
            assertThat(response.getBody().isFirst()).isTrue();
            assertThat(response.getBody().isLast()).isTrue();
        }

        @Test
        @DisplayName("should return all events with default pagination")
        void shouldReturnAllEventsWithDefaultPagination() {
            // Given
            UUID actorId = UUID.randomUUID();
            Instant now = Instant.now();
            createTestEvent("booking-service", "BOOKING_CREATED", "Booking", "BK-001", actorId, now);
            createTestEvent("booking-service", "BOOKING_CANCELLED", "Booking", "BK-002", actorId, now.minus(1, ChronoUnit.HOURS));

            // When
            ResponseEntity<PagedAuditEventResponse> response = getWithApiKey(
                    baseUrl, PagedAuditEventResponse.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getContent()).hasSize(2);
            assertThat(response.getBody().getTotalElements()).isEqualTo(2);
            assertThat(response.getBody().getPage()).isZero();
            assertThat(response.getBody().getSize()).isEqualTo(20);
        }

        @Test
        @DisplayName("should filter by service name")
        void shouldFilterByService() {
            // Given
            UUID actorId = UUID.randomUUID();
            Instant now = Instant.now();
            createTestEvent("booking-service", "BOOKING_CREATED", "Booking", "BK-001", actorId, now);
            createTestEvent("notification-service", "EMAIL_SENT", "Email", "EM-001", actorId, now);

            // When
            ResponseEntity<PagedAuditEventResponse> response = getWithApiKey(
                    baseUrl + "?service=booking-service", PagedAuditEventResponse.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getContent()).hasSize(1);
            assertThat(response.getBody().getContent().get(0).getService()).isEqualTo("booking-service");
        }

        @Test
        @DisplayName("should filter by action")
        void shouldFilterByAction() {
            // Given
            UUID actorId = UUID.randomUUID();
            Instant now = Instant.now();
            createTestEvent("booking-service", "BOOKING_CREATED", "Booking", "BK-001", actorId, now);
            createTestEvent("booking-service", "BOOKING_CANCELLED", "Booking", "BK-002", actorId, now);

            // When
            ResponseEntity<PagedAuditEventResponse> response = getWithApiKey(
                    baseUrl + "?action=BOOKING_CREATED", PagedAuditEventResponse.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getContent()).hasSize(1);
            assertThat(response.getBody().getContent().get(0).getAction()).isEqualTo("BOOKING_CREATED");
        }

        @Test
        @DisplayName("should filter by entity type and ID")
        void shouldFilterByEntityTypeAndId() {
            // Given
            UUID actorId = UUID.randomUUID();
            Instant now = Instant.now();
            createTestEvent("booking-service", "BOOKING_CREATED", "Booking", "BK-001", actorId, now);
            createTestEvent("booking-service", "USER_CREATED", "User", "U-001", actorId, now);

            // When
            ResponseEntity<PagedAuditEventResponse> response = getWithApiKey(
                    baseUrl + "?entityType=Booking&entityId=BK-001", PagedAuditEventResponse.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getContent()).hasSize(1);
            assertThat(response.getBody().getContent().get(0).getEntityType()).isEqualTo("Booking");
            assertThat(response.getBody().getContent().get(0).getEntityId()).isEqualTo("BK-001");
        }

        @Test
        @DisplayName("should filter by actor user ID")
        void shouldFilterByActorUserId() {
            // Given
            UUID actor1 = UUID.randomUUID();
            UUID actor2 = UUID.randomUUID();
            Instant now = Instant.now();
            createTestEvent("booking-service", "BOOKING_CREATED", "Booking", "BK-001", actor1, now);
            createTestEvent("booking-service", "BOOKING_CREATED", "Booking", "BK-002", actor2, now);

            // When
            ResponseEntity<PagedAuditEventResponse> response = getWithApiKey(
                    baseUrl + "?actorUserId=" + actor1, PagedAuditEventResponse.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getContent()).hasSize(1);
            assertThat(response.getBody().getContent().get(0).getActorUserId()).isEqualTo(actor1);
        }

        @Test
        @DisplayName("should filter by date range")
        void shouldFilterByDateRange() {
            // Given
            UUID actorId = UUID.randomUUID();
            Instant now = Instant.now();
            Instant yesterday = now.minus(1, ChronoUnit.DAYS);
            Instant twoDaysAgo = now.minus(2, ChronoUnit.DAYS);
            
            createTestEvent("booking-service", "BOOKING_CREATED", "Booking", "BK-001", actorId, now);
            createTestEvent("booking-service", "BOOKING_CANCELLED", "Booking", "BK-002", actorId, yesterday);
            createTestEvent("booking-service", "BOOKING_UPDATED", "Booking", "BK-003", actorId, twoDaysAgo);

            // When - filter for events in the last 36 hours
            String dateFrom = yesterday.minus(12, ChronoUnit.HOURS).toString();
            String dateTo = now.plus(1, ChronoUnit.HOURS).toString();
            
            ResponseEntity<PagedAuditEventResponse> response = getWithApiKey(
                    baseUrl + "?dateFrom=" + dateFrom + "&dateTo=" + dateTo, PagedAuditEventResponse.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getContent()).hasSize(2);
        }

        @Test
        @DisplayName("should paginate results")
        void shouldPaginateResults() {
            // Given - create 25 events
            UUID actorId = UUID.randomUUID();
            Instant now = Instant.now();
            for (int i = 0; i < 25; i++) {
                createTestEvent("booking-service", "ACTION_" + i, "Booking", "BK-" + i, actorId, now.minus(i, ChronoUnit.MINUTES));
            }

            // When - request page 1 with size 10
            ResponseEntity<PagedAuditEventResponse> response = getWithApiKey(
                    baseUrl + "?page=1&size=10", PagedAuditEventResponse.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getContent()).hasSize(10);
            assertThat(response.getBody().getPage()).isEqualTo(1);
            assertThat(response.getBody().getTotalElements()).isEqualTo(25);
            assertThat(response.getBody().getTotalPages()).isEqualTo(3);
            assertThat(response.getBody().isFirst()).isFalse();
            assertThat(response.getBody().isLast()).isFalse();
            assertThat(response.getBody().isHasNext()).isTrue();
            assertThat(response.getBody().isHasPrevious()).isTrue();
        }

        @Test
        @DisplayName("should sort by occurredAt descending by default")
        void shouldSortByOccurredAtDescByDefault() {
            // Given
            UUID actorId = UUID.randomUUID();
            Instant now = Instant.now();
            AuditEvent older = createTestEvent("booking-service", "OLDER", "Booking", "BK-001", actorId, now.minus(1, ChronoUnit.HOURS));
            AuditEvent newer = createTestEvent("booking-service", "NEWER", "Booking", "BK-002", actorId, now);

            // When
            ResponseEntity<PagedAuditEventResponse> response = getWithApiKey(
                    baseUrl, PagedAuditEventResponse.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getContent()).hasSize(2);
            assertThat(response.getBody().getContent().get(0).getAction()).isEqualTo("NEWER");
            assertThat(response.getBody().getContent().get(1).getAction()).isEqualTo("OLDER");
        }

        @Test
        @DisplayName("should combine multiple filters")
        void shouldCombineMultipleFilters() {
            // Given
            UUID actor1 = UUID.randomUUID();
            UUID actor2 = UUID.randomUUID();
            Instant now = Instant.now();
            
            createTestEvent("booking-service", "BOOKING_CREATED", "Booking", "BK-001", actor1, now);
            createTestEvent("booking-service", "BOOKING_CANCELLED", "Booking", "BK-002", actor1, now);
            createTestEvent("notification-service", "BOOKING_CREATED", "Booking", "BK-003", actor1, now);
            createTestEvent("booking-service", "BOOKING_CREATED", "Booking", "BK-004", actor2, now);

            // When - filter by service AND action AND actor
            ResponseEntity<PagedAuditEventResponse> response = getWithApiKey(
                    baseUrl + "?service=booking-service&action=BOOKING_CREATED&actorUserId=" + actor1, 
                    PagedAuditEventResponse.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getContent()).hasSize(1);
            assertThat(response.getBody().getContent().get(0).getEntityId()).isEqualTo("BK-001");
        }
    }

    @Nested
    @DisplayName("GET /api/v1/audit-events/{id}")
    class GetByIdTests {

        @Test
        @DisplayName("should return event by database ID")
        void shouldReturnEventById() {
            // Given
            UUID actorId = UUID.randomUUID();
            AuditEvent event = createTestEvent("booking-service", "BOOKING_CREATED", "Booking", "BK-001", actorId, Instant.now());

            // When
            ResponseEntity<AuditEventResponse> response = getWithApiKey(
                    baseUrl + "/" + event.getId(), AuditEventResponse.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getId()).isEqualTo(event.getId());
            assertThat(response.getBody().getEventId()).isEqualTo(event.getEventId());
        }

        @Test
        @DisplayName("should return 404 for non-existent ID")
        void shouldReturn404ForNonExistentId() {
            // When
            ResponseEntity<String> response = getWithApiKey(
                    baseUrl + "/99999", String.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("GET /api/v1/audit-events/by-event-id/{eventId}")
    class GetByEventIdTests {

        @Test
        @DisplayName("should return event by event ID")
        void shouldReturnEventByEventId() {
            // Given
            UUID actorId = UUID.randomUUID();
            AuditEvent event = createTestEvent("booking-service", "BOOKING_CREATED", "Booking", "BK-001", actorId, Instant.now());

            // When
            ResponseEntity<AuditEventResponse> response = getWithApiKey(
                    baseUrl + "/by-event-id/" + event.getEventId(), AuditEventResponse.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getEventId()).isEqualTo(event.getEventId());
        }

        @Test
        @DisplayName("should return 404 for non-existent event ID")
        void shouldReturn404ForNonExistentEventId() {
            // When
            ResponseEntity<String> response = getWithApiKey(
                    baseUrl + "/by-event-id/" + UUID.randomUUID(), String.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        }
    }
}
