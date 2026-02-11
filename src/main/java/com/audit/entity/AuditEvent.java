package com.audit.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Audit Event entity - append-only storage.
 * This entity represents an immutable audit log entry.
 * 
 * IMPORTANT: This entity should NEVER be updated or deleted.
 * Only INSERT operations are allowed to maintain audit integrity.
 */
@Entity
@Table(name = "audit_events", indexes = {
        @Index(name = "idx_audit_events_event_id", columnList = "eventId", unique = true),
        @Index(name = "idx_audit_events_occurred_at", columnList = "occurredAt"),
        @Index(name = "idx_audit_events_actor_user_id", columnList = "actorUserId"),
        @Index(name = "idx_audit_events_entity", columnList = "entityType, entityId"),
        @Index(name = "idx_audit_events_action", columnList = "action"),
        @Index(name = "idx_audit_events_service", columnList = "service")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(exclude = "payload")
@EqualsAndHashCode(of = "eventId")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Unique event identifier from source system.
     * Used for idempotency - duplicate events with same eventId are rejected.
     */
    @Column(name = "event_id", nullable = false, unique = true, updatable = false)
    private UUID eventId;

    /**
     * When the event actually occurred (from source system).
     */
    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    /**
     * Source service that generated the event.
     */
    @Column(name = "service", nullable = false, length = 100, updatable = false)
    private String service;

    /**
     * User ID of the actor who performed the action.
     */
    @Column(name = "actor_user_id", updatable = false)
    private UUID actorUserId;

    /**
     * Email of the actor.
     */
    @Column(name = "actor_email", length = 255, updatable = false)
    private String actorEmail;

    /**
     * Role of the actor.
     */
    @Column(name = "actor_role", length = 50, updatable = false)
    private String actorRole;

    /**
     * Action performed (e.g., BOOKING_CREATED, RESOURCE_DELETED).
     */
    @Column(name = "action", nullable = false, length = 100, updatable = false)
    private String action;

    /**
     * Type of entity affected (e.g., Booking, Resource).
     */
    @Column(name = "entity_type", nullable = false, length = 100, updatable = false)
    private String entityType;

    /**
     * ID of the entity affected.
     */
    @Column(name = "entity_id", nullable = false, length = 255, updatable = false)
    private String entityId;

    /**
     * Correlation ID for distributed tracing.
     */
    @Column(name = "correlation_id", length = 255, updatable = false)
    private String correlationId;

    /**
     * IP address of the request origin.
     */
    @Column(name = "ip", length = 45, updatable = false)
    private String ip;

    /**
     * User agent of the request.
     */
    @Column(name = "user_agent", columnDefinition = "TEXT", updatable = false)
    private String userAgent;

    /**
     * Complete original event payload as JSON.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb", updatable = false)
    private Map<String, Object> payload;

    /**
     * When the event was stored in the audit database.
     */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Set creation timestamp before persisting.
     */
    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
