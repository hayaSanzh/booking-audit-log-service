package com.audit.controller;

import com.audit.dto.AuditEventFilterRequest;
import com.audit.dto.AuditEventResponse;
import com.audit.dto.ErrorResponse;
import com.audit.dto.PagedAuditEventResponse;
import com.audit.exception.ResourceNotFoundException;
import com.audit.service.AuditEventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.PrintWriter;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * REST controller for audit events.
 * 
 * This is a READ-ONLY API (no POST/PUT/DELETE for events).
 * Events are created only via RabbitMQ consumer.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/audit-events")
@RequiredArgsConstructor
@Validated
@Tag(name = "Audit Events", description = "API for querying audit events")
public class AuditEventController {

    private final AuditEventService auditEventService;

    /**
     * Search audit events with filters and pagination.
     */
    @GetMapping
    @Operation(
            summary = "Search audit events",
            description = "Retrieve audit events with optional filters and pagination. " +
                    "Results are sorted by occurredAt descending by default."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Successful retrieval",
                    content = @Content(schema = @Schema(implementation = PagedAuditEventResponse.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid request parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<PagedAuditEventResponse> searchEvents(
            @Parameter(description = "Filter by date from (inclusive)")
            @RequestParam(required = false) Instant dateFrom,

            @Parameter(description = "Filter by date to (inclusive)")
            @RequestParam(required = false) Instant dateTo,

            @Parameter(description = "Filter by actor user ID")
            @RequestParam(required = false) UUID actorUserId,

            @Parameter(description = "Filter by entity type (e.g., BOOKING, USER)")
            @RequestParam(required = false) String entityType,

            @Parameter(description = "Filter by entity ID")
            @RequestParam(required = false) String entityId,

            @Parameter(description = "Filter by action (e.g., CREATED, UPDATED, DELETED)")
            @RequestParam(required = false) String action,

            @Parameter(description = "Filter by source service name")
            @RequestParam(required = false) String service,

            @Parameter(description = "Filter by correlation ID")
            @RequestParam(required = false) String correlationId,

            @Parameter(description = "Page number (0-based)")
            @RequestParam(defaultValue = "0") Integer page,

            @Parameter(description = "Page size (max 100)")
            @RequestParam(defaultValue = "20") Integer size,

            @Parameter(description = "Field to sort by (default: occurredAt)")
            @RequestParam(defaultValue = "occurredAt") String sortBy,

            @Parameter(description = "Sort direction: asc or desc (default: desc)")
            @RequestParam(defaultValue = "desc") String sortDirection
    ) {
        // Validate size limits
        if (size < 1) size = 1;
        if (size > 100) size = 100;
        if (page < 0) page = 0;

        // Build filter request
        AuditEventFilterRequest filter = AuditEventFilterRequest.builder()
                .dateFrom(dateFrom)
                .dateTo(dateTo)
                .actorUserId(actorUserId)
                .entityType(entityType)
                .entityId(entityId)
                .action(action)
                .service(service)
                .correlationId(correlationId)
                .page(page)
                .size(size)
                .sortBy(sortBy)
                .sortDirection(sortDirection)
                .build();

        log.debug("Searching audit events with filter: {}", filter);

        PagedAuditEventResponse response = auditEventService.searchEvents(filter);

        return ResponseEntity.ok(response);
    }

    /**
     * Get a single audit event by ID.
     */
    @GetMapping("/{id}")
    @Operation(
            summary = "Get audit event by ID",
            description = "Retrieve a single audit event by its database ID"
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Event found",
                    content = @Content(schema = @Schema(implementation = AuditEventResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<AuditEventResponse> getEventById(
            @Parameter(description = "Audit event database ID")
            @PathVariable Long id
    ) {
        log.debug("Getting audit event by id: {}", id);

        return auditEventService.findById(id)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResourceNotFoundException("AuditEvent", id));
    }

    /**
     * Get a single audit event by event ID (UUID).
     */
    @GetMapping("/by-event-id/{eventId}")
    @Operation(
            summary = "Get audit event by event ID",
            description = "Retrieve a single audit event by its unique event ID (UUID)"
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Event found",
                    content = @Content(schema = @Schema(implementation = AuditEventResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<AuditEventResponse> getEventByEventId(
            @Parameter(description = "Unique event ID (UUID)")
            @PathVariable UUID eventId
    ) {
        log.debug("Getting audit event by eventId: {}", eventId);

        return auditEventService.findByEventId(eventId)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResourceNotFoundException("AuditEvent", eventId));
    }

    /**
     * Export audit events as CSV.
     */
    @GetMapping(value = "/export", produces = "text/csv")
    @Operation(
            summary = "Export audit events as CSV",
            description = "Export audit events matching the filter criteria as a CSV file. " +
                    "Maximum 10,000 records per export."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "CSV file generated successfully"
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid request parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public void exportToCsv(
            @Parameter(description = "Filter by date from (inclusive)")
            @RequestParam(required = false) Instant dateFrom,

            @Parameter(description = "Filter by date to (inclusive)")
            @RequestParam(required = false) Instant dateTo,

            @Parameter(description = "Filter by actor user ID")
            @RequestParam(required = false) UUID actorUserId,

            @Parameter(description = "Filter by entity type")
            @RequestParam(required = false) String entityType,

            @Parameter(description = "Filter by entity ID")
            @RequestParam(required = false) String entityId,

            @Parameter(description = "Filter by action")
            @RequestParam(required = false) String action,

            @Parameter(description = "Filter by source service")
            @RequestParam(required = false) String service,

            @Parameter(description = "Filter by correlation ID")
            @RequestParam(required = false) String correlationId,

            HttpServletResponse response
    ) throws IOException {
        log.info("Exporting audit events to CSV");

        // Build filter request (max 10,000 for export)
        AuditEventFilterRequest filter = AuditEventFilterRequest.builder()
                .dateFrom(dateFrom)
                .dateTo(dateTo)
                .actorUserId(actorUserId)
                .entityType(entityType)
                .entityId(entityId)
                .action(action)
                .service(service)
                .correlationId(correlationId)
                .page(0)
                .size(10000)
                .sortBy("occurredAt")
                .sortDirection("desc")
                .build();

        PagedAuditEventResponse data = auditEventService.searchEvents(filter);

        // Set response headers
        String filename = "audit-events-" + DateTimeFormatter.ISO_INSTANT.format(Instant.now()).replace(":", "-") + ".csv";
        response.setContentType("text/csv");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"");
        response.setCharacterEncoding("UTF-8");

        // Write CSV
        try (PrintWriter writer = response.getWriter()) {
            // Header
            writer.println("id,eventId,occurredAt,service,action,entityType,entityId,actorUserId,actorEmail,actorRole,correlationId,ip,userAgent,createdAt");

            // Data rows
            for (AuditEventResponse event : data.getContent()) {
                writer.println(toCsvRow(event));
            }

            writer.flush();
        }

        log.info("Exported {} audit events to CSV", data.getContent().size());
    }

    /**
     * Convert an audit event to a CSV row.
     */
    private String toCsvRow(AuditEventResponse event) {
        return String.join(",",
                escapeCsv(event.getId()),
                escapeCsv(event.getEventId()),
                escapeCsv(event.getOccurredAt()),
                escapeCsv(event.getService()),
                escapeCsv(event.getAction()),
                escapeCsv(event.getEntityType()),
                escapeCsv(event.getEntityId()),
                escapeCsv(event.getActorUserId()),
                escapeCsv(event.getActorEmail()),
                escapeCsv(event.getActorRole()),
                escapeCsv(event.getCorrelationId()),
                escapeCsv(event.getIp()),
                escapeCsv(event.getUserAgent()),
                escapeCsv(event.getCreatedAt())
        );
    }

    /**
     * Escape a value for CSV format.
     */
    private String escapeCsv(Object value) {
        if (value == null) {
            return "";
        }
        String str = value.toString();
        // Escape quotes and wrap in quotes if contains comma, quote, or newline
        if (str.contains(",") || str.contains("\"") || str.contains("\n")) {
            return "\"" + str.replace("\"", "\"\"") + "\"";
        }
        return str;
    }
}
