package com.audit.specification;

import com.audit.entity.AuditEvent;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.UUID;

/**
 * JPA Specifications for dynamic AuditEvent queries.
 */
public final class AuditEventSpecifications {

    private AuditEventSpecifications() {
        // Utility class
    }

    /**
     * Filter by occurredAt >= dateFrom
     */
    public static Specification<AuditEvent> occurredAfter(Instant dateFrom) {
        return (root, query, cb) -> {
            if (dateFrom == null) return null;
            return cb.greaterThanOrEqualTo(root.get("occurredAt"), dateFrom);
        };
    }

    /**
     * Filter by occurredAt <= dateTo
     */
    public static Specification<AuditEvent> occurredBefore(Instant dateTo) {
        return (root, query, cb) -> {
            if (dateTo == null) return null;
            return cb.lessThanOrEqualTo(root.get("occurredAt"), dateTo);
        };
    }

    /**
     * Filter by actor user ID
     */
    public static Specification<AuditEvent> hasActorUserId(UUID actorUserId) {
        return (root, query, cb) -> {
            if (actorUserId == null) return null;
            return cb.equal(root.get("actorUserId"), actorUserId);
        };
    }

    /**
     * Filter by entity type
     */
    public static Specification<AuditEvent> hasEntityType(String entityType) {
        return (root, query, cb) -> {
            if (entityType == null || entityType.isBlank()) return null;
            return cb.equal(cb.lower(root.get("entityType")), entityType.toLowerCase());
        };
    }

    /**
     * Filter by entity ID
     */
    public static Specification<AuditEvent> hasEntityId(String entityId) {
        return (root, query, cb) -> {
            if (entityId == null || entityId.isBlank()) return null;
            return cb.equal(root.get("entityId"), entityId);
        };
    }

    /**
     * Filter by action
     */
    public static Specification<AuditEvent> hasAction(String action) {
        return (root, query, cb) -> {
            if (action == null || action.isBlank()) return null;
            return cb.equal(cb.upper(root.get("action")), action.toUpperCase());
        };
    }

    /**
     * Filter by service name
     */
    public static Specification<AuditEvent> hasService(String service) {
        return (root, query, cb) -> {
            if (service == null || service.isBlank()) return null;
            return cb.equal(cb.lower(root.get("service")), service.toLowerCase());
        };
    }

    /**
     * Filter by correlation ID
     */
    public static Specification<AuditEvent> hasCorrelationId(String correlationId) {
        return (root, query, cb) -> {
            if (correlationId == null || correlationId.isBlank()) return null;
            return cb.equal(root.get("correlationId"), correlationId);
        };
    }

    /**
     * Combine all filters
     */
    public static Specification<AuditEvent> withFilters(
            Instant dateFrom,
            Instant dateTo,
            UUID actorUserId,
            String entityType,
            String entityId,
            String action,
            String service,
            String correlationId) {
        
        return Specification
                .where(occurredAfter(dateFrom))
                .and(occurredBefore(dateTo))
                .and(hasActorUserId(actorUserId))
                .and(hasEntityType(entityType))
                .and(hasEntityId(entityId))
                .and(hasAction(action))
                .and(hasService(service))
                .and(hasCorrelationId(correlationId));
    }
}
