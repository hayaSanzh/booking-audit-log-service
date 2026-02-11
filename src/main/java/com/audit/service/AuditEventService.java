package com.audit.service;

import com.audit.dto.AuditEventDto;
import com.audit.dto.AuditEventFilterRequest;
import com.audit.dto.AuditEventResponse;
import com.audit.dto.PagedAuditEventResponse;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Service interface for audit events.
 * 
 * IMPORTANT: This service enforces append-only semantics.
 * Only save (INSERT) and read operations are allowed.
 * No update or delete operations are exposed.
 */
public interface AuditEventService {

    /**
     * Save a new audit event.
     * Returns empty if event with same eventId already exists (idempotency).
     *
     * @param dto the audit event DTO
     * @param rawPayload the raw JSON payload
     * @return saved event response, or empty if duplicate
     */
    Optional<AuditEventResponse> saveEvent(AuditEventDto dto, Map<String, Object> rawPayload);

    /**
     * Save a new audit event using DTO as payload.
     *
     * @param dto the audit event DTO
     * @return saved event response, or empty if duplicate
     */
    Optional<AuditEventResponse> saveEvent(AuditEventDto dto);

    /**
     * Check if an event with the given eventId already exists.
     *
     * @param eventId the event ID to check
     * @return true if exists
     */
    boolean existsByEventId(UUID eventId);

    /**
     * Find event by its database ID.
     *
     * @param id database ID
     * @return event response if found
     */
    Optional<AuditEventResponse> findById(Long id);

    /**
     * Find event by its event ID.
     *
     * @param eventId unique event ID
     * @return event response if found
     */
    Optional<AuditEventResponse> findByEventId(UUID eventId);

    /**
     * Get total count of audit events.
     *
     * @return total count
     */
    long count();

    /**
     * Search audit events with filters and pagination.
     *
     * @param filter filter and pagination parameters
     * @return paged response with matching events
     */
    PagedAuditEventResponse searchEvents(AuditEventFilterRequest filter);
}
