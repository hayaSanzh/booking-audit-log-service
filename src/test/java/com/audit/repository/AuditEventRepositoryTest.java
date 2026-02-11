package com.audit.repository;

import com.audit.entity.AuditEvent;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

/**
 * Integration tests for AuditEventRepository.
 * Requires Docker to be available for Testcontainers.
 * 
 * Run with: mvn test -Dtest=AuditEventRepositoryTest -DenableIntegrationTests=true
 * Or run all integration tests: mvn test -DenableIntegrationTests=true
 */
@DataJpaTest
@Testcontainers
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@DisplayName("AuditEventRepository Tests")
@Tag("integration")
class AuditEventRepositoryTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")
            .withDatabaseName("audit_test_db")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private AuditEventRepository repository;

    private AuditEvent createTestEvent(UUID eventId, String action) {
        return AuditEvent.builder()
                .eventId(eventId)
                .occurredAt(Instant.now())
                .service("booking-service")
                .actorUserId(UUID.randomUUID())
                .actorEmail("user@example.com")
                .actorRole("USER")
                .action(action)
                .entityType("Booking")
                .entityId(UUID.randomUUID().toString())
                .correlationId(UUID.randomUUID().toString())
                .ip("192.168.1.1")
                .userAgent("Mozilla/5.0")
                .payload(Map.of(
                        "eventId", eventId.toString(),
                        "action", action,
                        "data", Map.of("key", "value")
                ))
                .build();
    }

    @Nested
    @DisplayName("Insert Operations")
    class InsertTests {

        @Test
        @DisplayName("Should save audit event successfully")
        void shouldSaveAuditEvent() {
            // Given
            UUID eventId = UUID.randomUUID();
            AuditEvent event = createTestEvent(eventId, "BOOKING_CREATED");

            // When
            AuditEvent saved = repository.save(event);

            // Then
            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getEventId()).isEqualTo(eventId);
            assertThat(saved.getAction()).isEqualTo("BOOKING_CREATED");
            assertThat(saved.getCreatedAt()).isNotNull();
        }

        @Test
        @DisplayName("Should reject duplicate eventId")
        void shouldRejectDuplicateEventId() {
            // Given
            UUID eventId = UUID.randomUUID();
            AuditEvent event1 = createTestEvent(eventId, "BOOKING_CREATED");
            repository.saveAndFlush(event1);

            AuditEvent event2 = createTestEvent(eventId, "BOOKING_UPDATED");

            // When/Then
            assertThatThrownBy(() -> repository.saveAndFlush(event2))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        @DisplayName("Should allow same action with different eventId")
        void shouldAllowSameActionDifferentEventId() {
            // Given
            AuditEvent event1 = createTestEvent(UUID.randomUUID(), "BOOKING_CREATED");
            AuditEvent event2 = createTestEvent(UUID.randomUUID(), "BOOKING_CREATED");

            // When
            repository.save(event1);
            repository.save(event2);

            // Then
            assertThat(repository.count()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("Query Operations")
    class QueryTests {

        @BeforeEach
        void setup() {
            repository.deleteAll();
        }

        @Test
        @DisplayName("Should find by eventId")
        void shouldFindByEventId() {
            // Given
            UUID eventId = UUID.randomUUID();
            AuditEvent event = createTestEvent(eventId, "BOOKING_CREATED");
            repository.save(event);

            // When
            Optional<AuditEvent> found = repository.findByEventId(eventId);

            // Then
            assertThat(found).isPresent();
            assertThat(found.get().getEventId()).isEqualTo(eventId);
        }

        @Test
        @DisplayName("Should check existence by eventId")
        void shouldCheckExistenceByEventId() {
            // Given
            UUID existingId = UUID.randomUUID();
            UUID nonExistingId = UUID.randomUUID();
            repository.save(createTestEvent(existingId, "BOOKING_CREATED"));

            // When/Then
            assertThat(repository.existsByEventId(existingId)).isTrue();
            assertThat(repository.existsByEventId(nonExistingId)).isFalse();
        }

        @Test
        @DisplayName("Should find by action with pagination")
        void shouldFindByActionWithPagination() {
            // Given
            for (int i = 0; i < 5; i++) {
                repository.save(createTestEvent(UUID.randomUUID(), "BOOKING_CREATED"));
            }
            for (int i = 0; i < 3; i++) {
                repository.save(createTestEvent(UUID.randomUUID(), "BOOKING_CANCELED"));
            }

            // When
            Page<AuditEvent> page = repository.findByAction("BOOKING_CREATED", 
                    PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "occurredAt")));

            // Then
            assertThat(page.getTotalElements()).isEqualTo(5);
            assertThat(page.getContent()).hasSize(5);
        }

        @Test
        @DisplayName("Should find by service")
        void shouldFindByService() {
            // Given
            repository.save(createTestEvent(UUID.randomUUID(), "BOOKING_CREATED"));

            // When
            Page<AuditEvent> page = repository.findByService("booking-service", 
                    PageRequest.of(0, 10));

            // Then
            assertThat(page.getTotalElements()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("JSONB Payload Tests")
    class PayloadTests {

        @Test
        @DisplayName("Should store and retrieve JSONB payload")
        void shouldStoreAndRetrieveJsonbPayload() {
            // Given
            UUID eventId = UUID.randomUUID();
            Map<String, Object> payload = Map.of(
                    "eventId", eventId.toString(),
                    "data", Map.of(
                            "before", Map.of("status", "PENDING"),
                            "after", Map.of("status", "CONFIRMED")
                    ),
                    "nested", Map.of(
                            "level1", Map.of("level2", "value")
                    )
            );

            AuditEvent event = AuditEvent.builder()
                    .eventId(eventId)
                    .occurredAt(Instant.now())
                    .service("booking-service")
                    .action("BOOKING_CONFIRMED")
                    .entityType("Booking")
                    .entityId("123")
                    .payload(payload)
                    .build();

            // When
            repository.save(event);
            Optional<AuditEvent> found = repository.findByEventId(eventId);

            // Then
            assertThat(found).isPresent();
            assertThat(found.get().getPayload()).containsKey("data");
            assertThat(found.get().getPayload()).containsKey("nested");
        }
    }
}
