package com.audit.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Response DTO for audit event queries.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AuditEventResponse {

    private Long id;
    private UUID eventId;
    private Instant occurredAt;
    private String service;
    
    // Actor info
    private UUID actorUserId;
    private String actorEmail;
    private String actorRole;
    
    // Action and entity
    private String action;
    private String entityType;
    private String entityId;
    
    // Metadata
    private String correlationId;
    private String ip;
    private String userAgent;
    
    // Full payload
    private Map<String, Object> payload;
    
    // Timestamps
    private Instant createdAt;
}
