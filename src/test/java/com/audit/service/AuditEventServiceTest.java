package com.audit.service;

import com.audit.dto.AuditEventDto;
import com.audit.dto.AuditEventResponse;
import com.audit.entity.AuditEvent;
import com.audit.mapper.AuditEventMapper;
import com.audit.repository.AuditEventRepository;
import com.audit.service.impl.AuditEventServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuditEventService Tests")
class AuditEventServiceTest {

    @Mock
    private AuditEventRepository repository;

    @Mock
    private AuditEventMapper mapper;

    @InjectMocks
    private AuditEventServiceImpl service;

    private AuditEventDto createTestDto() {
        return AuditEventDto.builder()
                .eventId(UUID.randomUUID())
                .eventType("AUDIT_EVENT")
                .occurredAt(Instant.now())
                .service("booking-service")
                .actor(AuditEventDto.ActorDto.builder()
                        .userId(UUID.randomUUID())
                        .email("user@example.com")
                        .role("USER")
                        .build())
                .action("BOOKING_CREATED")
                .entity(AuditEventDto.EntityDto.builder()
                        .type("Booking")
                        .id(UUID.randomUUID().toString())
                        .build())
                .correlationId(UUID.randomUUID().toString())
                .build();
    }

    private AuditEvent createTestEntity(UUID eventId) {
        return AuditEvent.builder()
                .id(1L)
                .eventId(eventId)
                .occurredAt(Instant.now())
                .service("booking-service")
                .action("BOOKING_CREATED")
                .entityType("Booking")
                .entityId(UUID.randomUUID().toString())
                .payload(Map.of("test", "data"))
                .createdAt(Instant.now())
                .build();
    }

    private AuditEventResponse createTestResponse(UUID eventId) {
        return AuditEventResponse.builder()
                .id(1L)
                .eventId(eventId)
                .occurredAt(Instant.now())
                .service("booking-service")
                .action("BOOKING_CREATED")
                .entityType("Booking")
                .entityId(UUID.randomUUID().toString())
                .createdAt(Instant.now())
                .build();
    }

    @Nested
    @DisplayName("Save Event - Idempotency")
    class SaveEventTests {

        @Test
        @DisplayName("Should save new event successfully")
        void shouldSaveNewEvent() {
            // Given
            AuditEventDto dto = createTestDto();
            UUID eventId = dto.getEventId();
            AuditEvent entity = createTestEntity(eventId);
            AuditEventResponse response = createTestResponse(eventId);
            Map<String, Object> payload = Map.of("test", "data");

            when(repository.existsByEventId(eventId)).thenReturn(false);
            when(mapper.toEntity(dto, payload)).thenReturn(entity);
            when(repository.save(entity)).thenReturn(entity);
            when(mapper.toResponse(entity)).thenReturn(response);

            // When
            Optional<AuditEventResponse> result = service.saveEvent(dto, payload);

            // Then
            assertThat(result).isPresent();
            assertThat(result.get().getEventId()).isEqualTo(eventId);
            verify(repository).save(entity);
        }

        @Test
        @DisplayName("Should skip duplicate event (idempotency)")
        void shouldSkipDuplicateEvent() {
            // Given
            AuditEventDto dto = createTestDto();
            UUID eventId = dto.getEventId();

            when(repository.existsByEventId(eventId)).thenReturn(true);

            // When
            Optional<AuditEventResponse> result = service.saveEvent(dto, Map.of());

            // Then
            assertThat(result).isEmpty();
            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("Should handle concurrent duplicate gracefully")
        void shouldHandleConcurrentDuplicate() {
            // Given
            AuditEventDto dto = createTestDto();
            UUID eventId = dto.getEventId();
            AuditEvent entity = createTestEntity(eventId);
            Map<String, Object> payload = Map.of("test", "data");

            when(repository.existsByEventId(eventId)).thenReturn(false);
            when(mapper.toEntity(dto, payload)).thenReturn(entity);
            when(repository.save(entity)).thenThrow(new DataIntegrityViolationException("Duplicate"));

            // When
            Optional<AuditEventResponse> result = service.saveEvent(dto, payload);

            // Then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("Query Operations")
    class QueryTests {

        @Test
        @DisplayName("Should find by eventId")
        void shouldFindByEventId() {
            // Given
            UUID eventId = UUID.randomUUID();
            AuditEvent entity = createTestEntity(eventId);
            AuditEventResponse response = createTestResponse(eventId);

            when(repository.findByEventId(eventId)).thenReturn(Optional.of(entity));
            when(mapper.toResponse(entity)).thenReturn(response);

            // When
            Optional<AuditEventResponse> result = service.findByEventId(eventId);

            // Then
            assertThat(result).isPresent();
            assertThat(result.get().getEventId()).isEqualTo(eventId);
        }

        @Test
        @DisplayName("Should check existence by eventId")
        void shouldCheckExistence() {
            // Given
            UUID eventId = UUID.randomUUID();
            when(repository.existsByEventId(eventId)).thenReturn(true);

            // When
            boolean exists = service.existsByEventId(eventId);

            // Then
            assertThat(exists).isTrue();
        }
    }
}
