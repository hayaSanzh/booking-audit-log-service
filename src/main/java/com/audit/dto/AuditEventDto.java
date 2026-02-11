package com.audit.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * DTO for incoming audit events from RabbitMQ.
 * Matches the contract defined in the technical specification.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class AuditEventDto {

    /**
     * Unique event identifier (for idempotency).
     */
    @NotNull(message = "eventId is required")
    private UUID eventId;

    /**
     * Event type (should be AUDIT_EVENT).
     */
    @NotBlank(message = "eventType is required")
    private String eventType;

    /**
     * When the event occurred.
     */
    @NotNull(message = "occurredAt is required")
    private Instant occurredAt;

    /**
     * Source service name.
     */
    @NotBlank(message = "service is required")
    private String service;

    /**
     * Actor who performed the action.
     */
    @Valid
    private ActorDto actor;

    /**
     * Action performed.
     */
    @NotBlank(message = "action is required")
    private String action;

    /**
     * Entity affected by the action.
     */
    @Valid
    @NotNull(message = "entity is required")
    private EntityDto entity;

    /**
     * Correlation ID for distributed tracing.
     */
    private String correlationId;

    /**
     * Request metadata.
     */
    private RequestDto request;

    /**
     * Event data (before/after states).
     */
    private DataDto data;

    /**
     * Actor information.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ActorDto {
        private UUID userId;
        private String email;
        private String role;
    }

    /**
     * Entity information.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class EntityDto {
        @NotBlank(message = "entity.type is required")
        private String type;
        
        @NotBlank(message = "entity.id is required")
        private String id;
    }

    /**
     * Request metadata.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class RequestDto {
        private String ip;
        private String userAgent;
    }

    /**
     * Event data with before/after states.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DataDto {
        private Map<String, Object> before;
        private Map<String, Object> after;
    }
}
