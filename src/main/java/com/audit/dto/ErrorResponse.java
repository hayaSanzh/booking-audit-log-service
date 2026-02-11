package com.audit.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Unified error response format.
 */
@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Стандартный формат ошибки")
public class ErrorResponse {

    @Schema(description = "HTTP статус код", example = "400")
    private int status;

    @Schema(description = "Код ошибки", example = "VALIDATION_ERROR")
    private String error;

    @Schema(description = "Человекочитаемое сообщение", example = "Invalid request parameters")
    private String message;

    @Schema(description = "Путь запроса", example = "/api/v1/audit-events")
    private String path;

    @Schema(description = "Время возникновения ошибки")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant timestamp;

    @Schema(description = "Детали ошибок валидации")
    private List<FieldError> fieldErrors;

    @Schema(description = "Дополнительные детали")
    private Map<String, Object> details;

    @Data
    @Builder
    @Schema(description = "Ошибка конкретного поля")
    public static class FieldError {
        @Schema(description = "Имя поля", example = "dateFrom")
        private String field;

        @Schema(description = "Сообщение об ошибке", example = "must not be null")
        private String message;

        @Schema(description = "Отклонённое значение", example = "invalid-date")
        private Object rejectedValue;
    }
}
