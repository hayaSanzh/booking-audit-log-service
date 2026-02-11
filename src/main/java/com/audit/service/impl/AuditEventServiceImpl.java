package com.audit.service.impl;

import com.audit.dto.AuditEventDto;
import com.audit.dto.AuditEventFilterRequest;
import com.audit.dto.AuditEventResponse;
import com.audit.dto.PagedAuditEventResponse;
import com.audit.entity.AuditEvent;
import com.audit.mapper.AuditEventMapper;
import com.audit.repository.AuditEventRepository;
import com.audit.service.AuditEventService;
import com.audit.specification.AuditEventSpecifications;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Implementation of AuditEventService.
 * 
 * This service enforces APPEND-ONLY semantics:
 * - Only INSERT (save) operations are exposed
 * - No update or delete methods
 * - Idempotency is guaranteed via unique eventId constraint
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditEventServiceImpl implements AuditEventService {

    private final AuditEventRepository repository;
    private final AuditEventMapper mapper;

    @Override
    @Transactional
    public Optional<AuditEventResponse> saveEvent(AuditEventDto dto, Map<String, Object> rawPayload) {
        UUID eventId = dto.getEventId();
        
        // Check for duplicate (idempotency)
        if (repository.existsByEventId(eventId)) {
            log.info("Duplicate event detected, skipping: eventId={}", eventId);
            return Optional.empty();
        }

        try {
            AuditEvent entity = mapper.toEntity(dto, rawPayload);
            AuditEvent saved = repository.save(entity);
            
            log.info("Audit event saved: eventId={}, action={}, entity={}/{}", 
                    eventId, dto.getAction(), dto.getEntity().getType(), dto.getEntity().getId());
            
            return Optional.of(mapper.toResponse(saved));
            
        } catch (DataIntegrityViolationException e) {
            // Race condition: another thread inserted the same eventId
            log.warn("Concurrent duplicate detected for eventId={}, skipping", eventId);
            return Optional.empty();
        }
    }

    @Override
    @Transactional
    public Optional<AuditEventResponse> saveEvent(AuditEventDto dto) {
        return saveEvent(dto, null);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByEventId(UUID eventId) {
        return repository.existsByEventId(eventId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AuditEventResponse> findById(Long id) {
        return repository.findById(id)
                .map(mapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AuditEventResponse> findByEventId(UUID eventId) {
        return repository.findByEventId(eventId)
                .map(mapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public long count() {
        return repository.count();
    }

    @Override
    @Transactional(readOnly = true)
    public PagedAuditEventResponse searchEvents(AuditEventFilterRequest filter) {
        // Build specification from filters
        Specification<AuditEvent> spec = AuditEventSpecifications.withFilters(
                filter.getDateFrom(),
                filter.getDateTo(),
                filter.getActorUserId(),
                filter.getEntityType(),
                filter.getEntityId(),
                filter.getAction(),
                filter.getService(),
                filter.getCorrelationId()
        );

        // Build pageable with sorting
        Sort.Direction direction = "asc".equalsIgnoreCase(filter.getSortDirection()) 
                ? Sort.Direction.ASC 
                : Sort.Direction.DESC;
        
        Pageable pageable = PageRequest.of(
                filter.getPage(),
                filter.getSize(),
                Sort.by(direction, filter.getSortBy())
        );

        // Execute query
        Page<AuditEvent> page = repository.findAll(spec, pageable);

        // Map to response
        List<AuditEventResponse> content = page.getContent()
                .stream()
                .map(mapper::toResponse)
                .collect(Collectors.toList());

        log.debug("Search returned {} of {} total events", content.size(), page.getTotalElements());

        return PagedAuditEventResponse.builder()
                .content(content)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .first(page.isFirst())
                .last(page.isLast())
                .hasNext(page.hasNext())
                .hasPrevious(page.hasPrevious())
                .build();
    }

    // =========================================
    // NOTICE: No update() or delete() methods!
    // This is intentional for append-only audit.
    // =========================================
}
