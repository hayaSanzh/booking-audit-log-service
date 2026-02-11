package com.audit.mapper;

import com.audit.dto.AuditEventDto;
import com.audit.dto.AuditEventResponse;
import com.audit.entity.AuditEvent;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Mapper for converting between AuditEvent entity and DTOs.
 */
@Component
@RequiredArgsConstructor
public class AuditEventMapper {

    private final ObjectMapper objectMapper;

    /**
     * Convert incoming DTO to entity.
     */
    public AuditEvent toEntity(AuditEventDto dto, Map<String, Object> rawPayload) {
        AuditEvent.AuditEventBuilder builder = AuditEvent.builder()
                .eventId(dto.getEventId())
                .occurredAt(dto.getOccurredAt())
                .service(dto.getService())
                .action(dto.getAction())
                .entityType(dto.getEntity().getType())
                .entityId(dto.getEntity().getId())
                .correlationId(dto.getCorrelationId())
                .payload(rawPayload);

        // Actor info
        if (dto.getActor() != null) {
            builder.actorUserId(dto.getActor().getUserId())
                   .actorEmail(dto.getActor().getEmail())
                   .actorRole(dto.getActor().getRole());
        }

        // Request info
        if (dto.getRequest() != null) {
            builder.ip(dto.getRequest().getIp())
                   .userAgent(dto.getRequest().getUserAgent());
        }

        return builder.build();
    }

    /**
     * Convert DTO to entity using DTO as payload.
     */
    public AuditEvent toEntity(AuditEventDto dto) {
        Map<String, Object> payload = objectMapper.convertValue(dto, 
                new TypeReference<Map<String, Object>>() {});
        return toEntity(dto, payload);
    }

    /**
     * Convert entity to response DTO.
     */
    public AuditEventResponse toResponse(AuditEvent entity) {
        return AuditEventResponse.builder()
                .id(entity.getId())
                .eventId(entity.getEventId())
                .occurredAt(entity.getOccurredAt())
                .service(entity.getService())
                .actorUserId(entity.getActorUserId())
                .actorEmail(entity.getActorEmail())
                .actorRole(entity.getActorRole())
                .action(entity.getAction())
                .entityType(entity.getEntityType())
                .entityId(entity.getEntityId())
                .correlationId(entity.getCorrelationId())
                .ip(entity.getIp())
                .userAgent(entity.getUserAgent())
                .payload(entity.getPayload())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
