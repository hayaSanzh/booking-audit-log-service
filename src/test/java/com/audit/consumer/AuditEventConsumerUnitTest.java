package com.audit.consumer;

import com.audit.dto.AuditEventDto;
import com.audit.exception.ValidationException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

/**
 * Unit tests for audit event parsing and validation.
 * Tests the JSON parsing and Jakarta Validation logic without Spring context.
 */
@DisplayName("Audit Event Parsing & Validation")
class AuditEventConsumerUnitTest {

    private ObjectMapper objectMapper;
    private Validator validator;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Nested
    @DisplayName("JSON Parsing Tests")
    class JsonParsingTests {

        @Test
        @DisplayName("Should parse valid JSON with all fields")
        void parseValidJsonWithAllFields() throws JsonProcessingException {
            String json = """
                {
                    "eventId": "550e8400-e29b-41d4-a716-446655440000",
                    "eventType": "AUDIT_EVENT",
                    "occurredAt": "2026-02-07T10:30:00Z",
                    "service": "booking-service",
                    "action": "BOOKING_CREATED",
                    "entity": {
                        "type": "Booking",
                        "id": "BK-001"
                    },
                    "actor": {
                        "userId": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
                        "email": "user@example.com",
                        "role": "ADMIN"
                    },
                    "correlationId": "corr-456",
                    "request": {
                        "ip": "192.168.1.1",
                        "userAgent": "Mozilla/5.0"
                    }
                }
                """;

            AuditEventDto dto = objectMapper.readValue(json, AuditEventDto.class);

            assertThat(dto.getEventId()).isEqualTo(UUID.fromString("550e8400-e29b-41d4-a716-446655440000"));
            assertThat(dto.getEventType()).isEqualTo("AUDIT_EVENT");
            assertThat(dto.getOccurredAt()).isEqualTo(Instant.parse("2026-02-07T10:30:00Z"));
            assertThat(dto.getService()).isEqualTo("booking-service");
            assertThat(dto.getAction()).isEqualTo("BOOKING_CREATED");
            assertThat(dto.getEntity().getType()).isEqualTo("Booking");
            assertThat(dto.getEntity().getId()).isEqualTo("BK-001");
            assertThat(dto.getActor().getUserId()).isEqualTo(UUID.fromString("a1b2c3d4-e5f6-7890-abcd-ef1234567890"));
            assertThat(dto.getActor().getEmail()).isEqualTo("user@example.com");
            assertThat(dto.getActor().getRole()).isEqualTo("ADMIN");
            assertThat(dto.getCorrelationId()).isEqualTo("corr-456");
            assertThat(dto.getRequest().getIp()).isEqualTo("192.168.1.1");
        }

        @Test
        @DisplayName("Should parse minimal valid JSON")
        void parseMinimalValidJson() throws JsonProcessingException {
            String json = """
                {
                    "eventId": "550e8400-e29b-41d4-a716-446655440000",
                    "eventType": "AUDIT_EVENT",
                    "occurredAt": "2026-02-07T10:30:00Z",
                    "service": "booking-service",
                    "action": "BOOKING_CREATED",
                    "entity": {
                        "type": "Booking",
                        "id": "BK-001"
                    }
                }
                """;

            AuditEventDto dto = objectMapper.readValue(json, AuditEventDto.class);

            assertThat(dto.getEventId()).isNotNull();
            assertThat(dto.getEventType()).isEqualTo("AUDIT_EVENT");
            assertThat(dto.getActor()).isNull();
            assertThat(dto.getCorrelationId()).isNull();
            assertThat(dto.getRequest()).isNull();
            assertThat(dto.getData()).isNull();
        }

        @Test
        @DisplayName("Should ignore unknown fields")
        void ignoreUnknownFields() throws JsonProcessingException {
            String json = """
                {
                    "eventId": "550e8400-e29b-41d4-a716-446655440000",
                    "eventType": "AUDIT_EVENT",
                    "occurredAt": "2026-02-07T10:30:00Z",
                    "service": "booking-service",
                    "action": "BOOKING_CREATED",
                    "entity": {"type": "Booking", "id": "BK-001"},
                    "unknownField": "should be ignored",
                    "anotherUnknown": 12345
                }
                """;

            AuditEventDto dto = objectMapper.readValue(json, AuditEventDto.class);

            assertThat(dto.getEventId()).isNotNull();
            assertThat(dto.getAction()).isEqualTo("BOOKING_CREATED");
        }

        @Test
        @DisplayName("Should throw exception for invalid JSON syntax")
        void throwExceptionForInvalidJson() {
            String invalidJson = "{ not valid json }";

            assertThatThrownBy(() -> objectMapper.readValue(invalidJson, AuditEventDto.class))
                    .isInstanceOf(JsonProcessingException.class);
        }

        @Test
        @DisplayName("Should throw exception for invalid UUID format")
        void throwExceptionForInvalidUuid() {
            String json = """
                {
                    "eventId": "not-a-valid-uuid",
                    "eventType": "AUDIT_EVENT",
                    "occurredAt": "2026-02-07T10:30:00Z",
                    "service": "booking-service",
                    "action": "BOOKING_CREATED",
                    "entity": {"type": "Booking", "id": "BK-001"}
                }
                """;

            assertThatThrownBy(() -> objectMapper.readValue(json, AuditEventDto.class))
                    .isInstanceOf(JsonProcessingException.class);
        }

        @Test
        @DisplayName("Should throw exception for invalid timestamp format")
        void throwExceptionForInvalidTimestamp() {
            String json = """
                {
                    "eventId": "550e8400-e29b-41d4-a716-446655440000",
                    "eventType": "AUDIT_EVENT",
                    "occurredAt": "not-a-timestamp",
                    "service": "booking-service",
                    "action": "BOOKING_CREATED",
                    "entity": {"type": "Booking", "id": "BK-001"}
                }
                """;

            assertThatThrownBy(() -> objectMapper.readValue(json, AuditEventDto.class))
                    .isInstanceOf(JsonProcessingException.class);
        }

        @Test
        @DisplayName("Should parse event with data before/after")
        void parseEventWithData() throws JsonProcessingException {
            String json = """
                {
                    "eventId": "550e8400-e29b-41d4-a716-446655440000",
                    "eventType": "AUDIT_EVENT",
                    "occurredAt": "2026-02-07T10:30:00Z",
                    "service": "booking-service",
                    "action": "BOOKING_UPDATED",
                    "entity": {"type": "Booking", "id": "BK-001"},
                    "data": {
                        "before": {"status": "PENDING"},
                        "after": {"status": "CONFIRMED"}
                    }
                }
                """;

            AuditEventDto dto = objectMapper.readValue(json, AuditEventDto.class);

            assertThat(dto.getData()).isNotNull();
            assertThat(dto.getData().getBefore()).containsEntry("status", "PENDING");
            assertThat(dto.getData().getAfter()).containsEntry("status", "CONFIRMED");
        }
    }

    @Nested
    @DisplayName("Validation Tests")
    class ValidationTests {

        @Test
        @DisplayName("Should pass validation for valid DTO")
        void passValidationForValidDto() {
            AuditEventDto dto = createValidDto();

            Set<ConstraintViolation<AuditEventDto>> violations = validator.validate(dto);

            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("Should fail validation when eventId is null")
        void failValidationWhenEventIdNull() {
            AuditEventDto dto = createValidDto();
            dto.setEventId(null);

            Set<ConstraintViolation<AuditEventDto>> violations = validator.validate(dto);

            assertThat(violations).hasSize(1);
            assertThat(violations.iterator().next().getPropertyPath().toString()).isEqualTo("eventId");
            assertThat(violations.iterator().next().getMessage()).contains("required");
        }

        @Test
        @DisplayName("Should fail validation when eventType is blank")
        void failValidationWhenEventTypeBlank() {
            AuditEventDto dto = createValidDto();
            dto.setEventType("");

            Set<ConstraintViolation<AuditEventDto>> violations = validator.validate(dto);

            assertThat(violations).hasSize(1);
            assertThat(violations.iterator().next().getPropertyPath().toString()).isEqualTo("eventType");
        }

        @Test
        @DisplayName("Should fail validation when occurredAt is null")
        void failValidationWhenOccurredAtNull() {
            AuditEventDto dto = createValidDto();
            dto.setOccurredAt(null);

            Set<ConstraintViolation<AuditEventDto>> violations = validator.validate(dto);

            assertThat(violations).hasSize(1);
            assertThat(violations.iterator().next().getPropertyPath().toString()).isEqualTo("occurredAt");
        }

        @Test
        @DisplayName("Should fail validation when service is blank")
        void failValidationWhenServiceBlank() {
            AuditEventDto dto = createValidDto();
            dto.setService("   ");

            Set<ConstraintViolation<AuditEventDto>> violations = validator.validate(dto);

            assertThat(violations).hasSize(1);
            assertThat(violations.iterator().next().getPropertyPath().toString()).isEqualTo("service");
        }

        @Test
        @DisplayName("Should fail validation when action is null")
        void failValidationWhenActionNull() {
            AuditEventDto dto = createValidDto();
            dto.setAction(null);

            Set<ConstraintViolation<AuditEventDto>> violations = validator.validate(dto);

            assertThat(violations).hasSize(1);
            assertThat(violations.iterator().next().getPropertyPath().toString()).isEqualTo("action");
        }

        @Test
        @DisplayName("Should fail validation when entity is null")
        void failValidationWhenEntityNull() {
            AuditEventDto dto = createValidDto();
            dto.setEntity(null);

            Set<ConstraintViolation<AuditEventDto>> violations = validator.validate(dto);

            assertThat(violations).hasSize(1);
            assertThat(violations.iterator().next().getPropertyPath().toString()).isEqualTo("entity");
        }

        @Test
        @DisplayName("Should fail validation when entity.type is blank")
        void failValidationWhenEntityTypeBlank() {
            AuditEventDto dto = createValidDto();
            dto.getEntity().setType("");

            Set<ConstraintViolation<AuditEventDto>> violations = validator.validate(dto);

            assertThat(violations).hasSize(1);
            assertThat(violations.iterator().next().getPropertyPath().toString()).isEqualTo("entity.type");
        }

        @Test
        @DisplayName("Should fail validation when entity.id is blank")
        void failValidationWhenEntityIdBlank() {
            AuditEventDto dto = createValidDto();
            dto.getEntity().setId("");

            Set<ConstraintViolation<AuditEventDto>> violations = validator.validate(dto);

            assertThat(violations).hasSize(1);
            assertThat(violations.iterator().next().getPropertyPath().toString()).isEqualTo("entity.id");
        }

        @Test
        @DisplayName("Should collect multiple validation errors")
        void collectMultipleValidationErrors() {
            AuditEventDto dto = AuditEventDto.builder()
                    .eventId(null)
                    .eventType("")
                    .occurredAt(null)
                    .service("")
                    .action(null)
                    .entity(null)
                    .build();

            Set<ConstraintViolation<AuditEventDto>> violations = validator.validate(dto);

            assertThat(violations).hasSizeGreaterThanOrEqualTo(5);
        }

        @Test
        @DisplayName("Should pass validation with optional fields null")
        void passValidationWithOptionalFieldsNull() {
            AuditEventDto dto = createValidDto();
            dto.setActor(null);
            dto.setCorrelationId(null);
            dto.setRequest(null);
            dto.setData(null);

            Set<ConstraintViolation<AuditEventDto>> violations = validator.validate(dto);

            assertThat(violations).isEmpty();
        }

        private AuditEventDto createValidDto() {
            return AuditEventDto.builder()
                    .eventId(UUID.randomUUID())
                    .eventType("AUDIT_EVENT")
                    .occurredAt(Instant.now())
                    .service("booking-service")
                    .action("BOOKING_CREATED")
                    .entity(AuditEventDto.EntityDto.builder()
                            .type("Booking")
                            .id("BK-001")
                            .build())
                    .build();
        }
    }

    @Nested
    @DisplayName("Edge Cases")
    class EdgeCaseTests {

        @Test
        @DisplayName("Should handle empty JSON object")
        void handleEmptyJsonObject() throws JsonProcessingException {
            String json = "{}";

            AuditEventDto dto = objectMapper.readValue(json, AuditEventDto.class);
            Set<ConstraintViolation<AuditEventDto>> violations = validator.validate(dto);

            assertThat(dto).isNotNull();
            assertThat(violations).hasSizeGreaterThanOrEqualTo(5);
        }

        @Test
        @DisplayName("Should handle very long strings")
        void handleVeryLongStrings() throws JsonProcessingException {
            String longString = "A".repeat(10000);
            String json = String.format("""
                {
                    "eventId": "550e8400-e29b-41d4-a716-446655440000",
                    "eventType": "AUDIT_EVENT",
                    "occurredAt": "2026-02-07T10:30:00Z",
                    "service": "booking-service",
                    "action": "%s",
                    "entity": {"type": "Booking", "id": "BK-001"}
                }
                """, longString);

            AuditEventDto dto = objectMapper.readValue(json, AuditEventDto.class);

            assertThat(dto.getAction()).hasSize(10000);
        }

        @Test
        @DisplayName("Should handle special characters in strings")
        void handleSpecialCharacters() throws JsonProcessingException {
            String json = """
                {
                    "eventId": "550e8400-e29b-41d4-a716-446655440000",
                    "eventType": "AUDIT_EVENT",
                    "occurredAt": "2026-02-07T10:30:00Z",
                    "service": "booking-service",
                    "action": "ACTION_WITH_UNICODE_Ψ_中文_🎉",
                    "entity": {"type": "Booking", "id": "BK-001/sub\\nitem"}
                }
                """;

            AuditEventDto dto = objectMapper.readValue(json, AuditEventDto.class);

            assertThat(dto.getAction()).contains("Ψ", "中文", "🎉");
        }

        @Test
        @DisplayName("Should handle null in JSON fields")
        void handleNullInJsonFields() throws JsonProcessingException {
            String json = """
                {
                    "eventId": "550e8400-e29b-41d4-a716-446655440000",
                    "eventType": "AUDIT_EVENT",
                    "occurredAt": "2026-02-07T10:30:00Z",
                    "service": "booking-service",
                    "action": "BOOKING_CREATED",
                    "entity": {"type": "Booking", "id": "BK-001"},
                    "actor": null,
                    "correlationId": null
                }
                """;

            AuditEventDto dto = objectMapper.readValue(json, AuditEventDto.class);

            assertThat(dto.getActor()).isNull();
            assertThat(dto.getCorrelationId()).isNull();
        }

        @Test
        @DisplayName("Should handle nested data objects")
        void handleNestedDataObjects() throws JsonProcessingException {
            String json = """
                {
                    "eventId": "550e8400-e29b-41d4-a716-446655440000",
                    "eventType": "AUDIT_EVENT",
                    "occurredAt": "2026-02-07T10:30:00Z",
                    "service": "booking-service",
                    "action": "BOOKING_UPDATED",
                    "entity": {"type": "Booking", "id": "BK-001"},
                    "data": {
                        "before": {
                            "nested": {
                                "deep": {
                                    "value": 123
                                }
                            }
                        },
                        "after": {
                            "array": [1, 2, 3],
                            "boolean": true
                        }
                    }
                }
                """;

            AuditEventDto dto = objectMapper.readValue(json, AuditEventDto.class);

            assertThat(dto.getData()).isNotNull();
            assertThat(dto.getData().getBefore()).containsKey("nested");
            assertThat(dto.getData().getAfter()).containsKey("array");
        }
    }
}
