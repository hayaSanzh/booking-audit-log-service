package com.audit.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Paginated response wrapper for audit events.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Страница результатов поиска аудит-событий")
public class PagedAuditEventResponse {

    @Schema(description = "Список аудит-событий")
    private List<AuditEventResponse> content;

    @Schema(description = "Номер текущей страницы (0-based)")
    private int page;

    @Schema(description = "Размер страницы")
    private int size;

    @Schema(description = "Общее количество элементов")
    private long totalElements;

    @Schema(description = "Общее количество страниц")
    private int totalPages;

    @Schema(description = "Первая ли это страница")
    private boolean first;

    @Schema(description = "Последняя ли это страница")
    private boolean last;

    @Schema(description = "Есть ли следующая страница")
    private boolean hasNext;

    @Schema(description = "Есть ли предыдущая страница")
    private boolean hasPrevious;
}
