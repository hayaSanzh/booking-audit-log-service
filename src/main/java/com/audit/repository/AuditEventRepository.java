package com.audit.repository;

import com.audit.entity.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for AuditEvent entity.
 * 
 * IMPORTANT: This repository is READ + INSERT only.
 * No update or delete operations should be used to maintain audit integrity.
 * 
 * The append-only nature is enforced at the service layer.
 */
@Repository
public interface AuditEventRepository extends JpaRepository<AuditEvent, Long>, 
                                              JpaSpecificationExecutor<AuditEvent> {

    /**
     * Check if an event with the given eventId already exists (for idempotency).
     */
    boolean existsByEventId(UUID eventId);

    /**
     * Find event by its unique event ID.
     */
    Optional<AuditEvent> findByEventId(UUID eventId);

    /**
     * Find events by service name.
     */
    Page<AuditEvent> findByService(String service, Pageable pageable);

    /**
     * Find events by action type.
     */
    Page<AuditEvent> findByAction(String action, Pageable pageable);

    /**
     * Find events by entity type and entity ID.
     */
    Page<AuditEvent> findByEntityTypeAndEntityId(String entityType, String entityId, Pageable pageable);

    /**
     * Find events by actor user ID.
     */
    Page<AuditEvent> findByActorUserId(UUID actorUserId, Pageable pageable);

    /**
     * Find events occurred within a time range.
     */
    Page<AuditEvent> findByOccurredAtBetween(Instant from, Instant to, Pageable pageable);

    /**
     * Find events by service and time range.
     */
    @Query("SELECT e FROM AuditEvent e WHERE e.service = :service " +
           "AND e.occurredAt >= :from AND e.occurredAt <= :to")
    Page<AuditEvent> findByServiceAndTimeRange(
            @Param("service") String service,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);

    /**
     * Count events by service.
     */
    long countByService(String service);

    /**
     * Count events by action.
     */
    long countByAction(String action);
}
