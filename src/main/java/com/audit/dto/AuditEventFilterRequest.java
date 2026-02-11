package com.audit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;
import java.util.UUID;

/**
 * Request DTO for filtering audit events.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Фильтры для поиска аудит-событий")
public class AuditEventFilterRequest {

    @Schema(description = "Начало периода (включительно)", example = "2026-01-01T00:00:00Z")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private Instant dateFrom;

    @Schema(description = "Конец периода (включительно)", example = "2026-12-31T23:59:59Z")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private Instant dateTo;

    @Schema(description = "ID пользователя-актора", example = "123e4567-e89b-12d3-a456-426614174000")
    private UUID actorUserId;

    @Schema(description = "Тип сущности", example = "Booking")
    private String entityType;

    @Schema(description = "ID сущности", example = "BK-12345")
    private String entityId;

    @Schema(description = "Действие", example = "BOOKING_CREATED")
    private String action;

    @Schema(description = "Имя сервиса-источника", example = "booking-service")
    private String service;

    @Schema(description = "Correlation ID для трейсинга", example = "corr-123")
    private String correlationId;

    @Schema(description = "Номер страницы (0-based)", example = "0")
    @Min(0)
    @Builder.Default
    private Integer page = 0;

    @Schema(description = "Размер страницы", example = "20")
    @Min(1)
    @Max(100)
    @Builder.Default
    private Integer size = 20;

    @Schema(description = "Поле для сортировки", example = "occurredAt")
    @Builder.Default
    private String sortBy = "occurredAt";

    @Schema(description = "Направление сортировки", example = "desc")
    @Builder.Default
    private String sortDirection = "desc";
}
