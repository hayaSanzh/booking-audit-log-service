package com.audit.consumer;

import com.audit.dto.AuditEventDto;
import com.audit.entity.AuditEvent;
import com.audit.repository.AuditEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Integration tests for AuditEventConsumer using Testcontainers.
 * 
 * Tests the full flow: RabbitMQ message -> Consumer -> Database.
 * Uses real PostgreSQL and RabbitMQ containers.
 */
@Tag("integration")
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("Audit Event Consumer Integration Tests")
class AuditEventConsumerIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")
            .withDatabaseName("audit_test_db")
            .withUsername("audit_test")
            .withPassword("audit_test_pass");

    @Container
    static RabbitMQContainer rabbitmq = new RabbitMQContainer("rabbitmq:3.12-management-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        // PostgreSQL
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        
        // RabbitMQ
        registry.add("spring.rabbitmq.host", rabbitmq::getHost);
        registry.add("spring.rabbitmq.port", rabbitmq::getAmqpPort);
        registry.add("spring.rabbitmq.username", () -> "guest");
        registry.add("spring.rabbitmq.password", () -> "guest");
        
        // Disable security for tests
        registry.add("audit.security.enabled", () -> "false");
    }

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        auditEventRepository.deleteAll();
    }

    @Nested
    @DisplayName("Successful Processing")
    class SuccessfulProcessingTests {

        @Test
        @DisplayName("Should consume message and save to database")
        void shouldConsumeAndSave() throws Exception {
            // Given
            UUID eventId = UUID.randomUUID();
            String message = createValidEventJson(eventId, "BOOKING_CREATED", "Booking", "BK-001");

            // When
            sendMessage("audit.booking.created", message);

            // Then
            await().atMost(10, TimeUnit.SECONDS).untilAsserted(() -> {
                Optional<AuditEvent> saved = auditEventRepository.findByEventId(eventId);
                assertThat(saved).isPresent();
                assertThat(saved.get().getAction()).isEqualTo("BOOKING_CREATED");
                assertThat(saved.get().getEntityType()).isEqualTo("Booking");
                assertThat(saved.get().getEntityId()).isEqualTo("BK-001");
                assertThat(saved.get().getService()).isEqualTo("booking-service");
            });
        }

        @Test
        @DisplayName("Should save event with all optional fields")
        void shouldSaveWithOptionalFields() throws Exception {
            // Given
            UUID eventId = UUID.randomUUID();
            String correlationId = "corr-" + UUID.randomUUID();
            String message = createFullEventJson(eventId, correlationId);

            // When
            sendMessage("audit.booking.created", message);

            // Then
            await().atMost(10, TimeUnit.SECONDS).untilAsserted(() -> {
                Optional<AuditEvent> saved = auditEventRepository.findByEventId(eventId);
                assertThat(saved).isPresent();
                
                AuditEvent event = saved.get();
                assertThat(event.getActorUserId()).isEqualTo("user-123");
                assertThat(event.getActorEmail()).isEqualTo("user@example.com");
                assertThat(event.getActorRole()).isEqualTo("ADMIN");
                assertThat(event.getCorrelationId()).isEqualTo(correlationId);
                assertThat(event.getIp()).isEqualTo("192.168.1.1");
                assertThat(event.getUserAgent()).isEqualTo("Mozilla/5.0");
            });
        }

        @Test
        @DisplayName("Should handle multiple messages in sequence")
        void shouldHandleMultipleMessages() throws Exception {
            // Given
            int messageCount = 5;
            for (int i = 0; i < messageCount; i++) {
                UUID eventId = UUID.randomUUID();
                String message = createValidEventJson(eventId, "BOOKING_CREATED", "Booking", "BK-00" + i);
                sendMessage("audit.booking.created", message);
            }

            // Then
            await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> {
                long count = auditEventRepository.count();
                assertThat(count).isEqualTo(messageCount);
            });
        }
    }

    @Nested
    @DisplayName("Idempotency")
    class IdempotencyTests {

        @Test
        @DisplayName("Should ignore duplicate eventId")
        void shouldIgnoreDuplicate() throws Exception {
            // Given
            UUID eventId = UUID.randomUUID();
            String message = createValidEventJson(eventId, "BOOKING_CREATED", "Booking", "BK-001");

            // When - send same message twice
            sendMessage("audit.booking.created", message);
            
            await().atMost(10, TimeUnit.SECONDS).untilAsserted(() -> {
                assertThat(auditEventRepository.count()).isEqualTo(1);
            });

            sendMessage("audit.booking.created", message);

            // Then - still only 1 record
            Thread.sleep(2000); // Wait for potential duplicate processing
            assertThat(auditEventRepository.count()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("Validation Errors (DLQ)")
    class ValidationErrorTests {

        @Test
        @DisplayName("Should reject invalid JSON and send to DLQ")
        void shouldRejectInvalidJson() throws Exception {
            // Given
            String invalidJson = "{ this is not valid json }";
            long initialCount = auditEventRepository.count();

            // When
            sendMessage("audit.booking.created", invalidJson);

            // Then - message not saved, went to DLQ
            Thread.sleep(3000);
            assertThat(auditEventRepository.count()).isEqualTo(initialCount);
            
            // Check DLQ has the message
            Message dlqMessage = rabbitTemplate.receive("audit.events.dlq", 5000);
            assertThat(dlqMessage).isNotNull();
        }

        @Test
        @DisplayName("Should reject event without required fields")
        void shouldRejectMissingRequiredFields() throws Exception {
            // Given - missing eventId
            String invalidEvent = """
                {
                    "eventType": "AUDIT_EVENT",
                    "occurredAt": "2026-02-07T10:30:00Z",
                    "service": "booking-service",
                    "action": "BOOKING_CREATED",
                    "entity": {"type": "Booking", "id": "BK-001"}
                }
                """;
            long initialCount = auditEventRepository.count();

            // When
            sendMessage("audit.booking.created", invalidEvent);

            // Then
            Thread.sleep(3000);
            assertThat(auditEventRepository.count()).isEqualTo(initialCount);
            
            Message dlqMessage = rabbitTemplate.receive("audit.events.dlq", 5000);
            assertThat(dlqMessage).isNotNull();
        }

        @Test
        @DisplayName("Should reject event with blank required fields")
        void shouldRejectBlankRequiredFields() throws Exception {
            // Given - blank action
            String invalidEvent = String.format("""
                {
                    "eventId": "%s",
                    "eventType": "AUDIT_EVENT",
                    "occurredAt": "2026-02-07T10:30:00Z",
                    "service": "booking-service",
                    "action": "",
                    "entity": {"type": "Booking", "id": "BK-001"}
                }
                """, UUID.randomUUID());
            long initialCount = auditEventRepository.count();

            // When
            sendMessage("audit.booking.created", invalidEvent);

            // Then
            Thread.sleep(3000);
            assertThat(auditEventRepository.count()).isEqualTo(initialCount);
        }
    }

    @Nested
    @DisplayName("Payload Storage")
    class PayloadStorageTests {

        @Test
        @DisplayName("Should store raw payload as JSONB")
        void shouldStoreRawPayload() throws Exception {
            // Given
            UUID eventId = UUID.randomUUID();
            String message = String.format("""
                {
                    "eventId": "%s",
                    "eventType": "AUDIT_EVENT",
                    "occurredAt": "2026-02-07T10:30:00Z",
                    "service": "booking-service",
                    "action": "BOOKING_CREATED",
                    "entity": {"type": "Booking", "id": "BK-001"},
                    "data": {
                        "before": null,
                        "after": {"status": "CONFIRMED", "amount": 150.50}
                    },
                    "customField": "should be stored"
                }
                """, eventId);

            // When
            sendMessage("audit.booking.created", message);

            // Then
            await().atMost(10, TimeUnit.SECONDS).untilAsserted(() -> {
                Optional<AuditEvent> saved = auditEventRepository.findByEventId(eventId);
                assertThat(saved).isPresent();
                
                Map<String, Object> payload = saved.get().getPayload();
                assertThat(payload).isNotNull();
                assertThat(payload).containsKey("customField");
                assertThat(payload).containsKey("data");
            });
        }
    }

    // Helper methods

    private void sendMessage(String routingKey, String body) {
        MessageProperties props = new MessageProperties();
        props.setContentType("application/json");
        
        Message message = MessageBuilder
                .withBody(body.getBytes(StandardCharsets.UTF_8))
                .andProperties(props)
                .build();
        
        rabbitTemplate.send("audit.events.x", routingKey, message);
    }

    private String createValidEventJson(UUID eventId, String action, String entityType, String entityId) {
        return String.format("""
            {
                "eventId": "%s",
                "eventType": "AUDIT_EVENT",
                "occurredAt": "%s",
                "service": "booking-service",
                "action": "%s",
                "entity": {
                    "type": "%s",
                    "id": "%s"
                }
            }
            """, eventId, Instant.now(), action, entityType, entityId);
    }

    private String createFullEventJson(UUID eventId, String correlationId) {
        return String.format("""
            {
                "eventId": "%s",
                "eventType": "AUDIT_EVENT",
                "occurredAt": "%s",
                "service": "booking-service",
                "action": "BOOKING_CREATED",
                "entity": {
                    "type": "Booking",
                    "id": "BK-001"
                },
                "actor": {
                    "userId": "user-123",
                    "email": "user@example.com",
                    "role": "ADMIN"
                },
                "correlationId": "%s",
                "request": {
                    "ip": "192.168.1.1",
                    "userAgent": "Mozilla/5.0"
                },
                "data": {
                    "before": null,
                    "after": {"status": "CONFIRMED"}
                }
            }
            """, eventId, Instant.now(), correlationId);
    }
}
