package com.audit.consumer;

import com.audit.config.RabbitMQConfig;
import com.audit.dto.AuditEventDto;
import com.audit.dto.AuditEventResponse;
import com.audit.exception.TechnicalException;
import com.audit.exception.ValidationException;
import com.audit.rabbitmq.RetryService;
import com.audit.service.AuditEventService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * RabbitMQ Consumer for Audit Events.
 * 
 * Listens to audit.events.q and processes incoming audit events.
 * Events are validated, transformed, and stored in the database.
 * 
 * Error Handling Strategy:
 * - Validation errors (bad JSON, missing fields) → DLQ immediately
 * - Technical errors (DB down, network issues) → Retry with backoff
 * - After max retries → DLQ
 * 
 * Idempotency is guaranteed by unique eventId constraint.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuditEventConsumer {

    private final AuditEventService auditEventService;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final RetryService retryService;

    /**
     * Process incoming audit event from RabbitMQ.
     * 
     * @param message the raw AMQP message
     */
    @RabbitListener(queues = RabbitMQConfig.AUDIT_QUEUE)
    public void handleAuditEvent(Message message) {
        String messageBody = new String(message.getBody());
        String routingKey = message.getMessageProperties().getReceivedRoutingKey();
        int attempt = retryService.getAttempt(message);
        
        log.info("Processing audit event: routingKey={}, attempt={}", routingKey, attempt);
        log.debug("Message body: {}", messageBody);

        try {
            // Step 1: Parse JSON (validation error if fails)
            Map<String, Object> rawPayload = parseJson(messageBody);

            // Step 2: Parse to DTO (validation error if fails)
            AuditEventDto dto = parseDto(messageBody);

            // Step 3: Validate DTO (validation error if fails)
            validateDto(dto, routingKey);

            // Step 4: Save to database (technical error if fails)
            saveEvent(dto, rawPayload);

            // Success - message will be auto-acked
            log.info("Audit event processed successfully: eventId={}, attempt={}", 
                    dto.getEventId(), attempt);

        } catch (ValidationException e) {
            // Validation errors → DLQ immediately (not retryable)
            log.warn("Validation error, sending to DLQ: routingKey={}, error={}", 
                    routingKey, e.getMessage());
            retryService.sendToDlq(message, e.getMessage(), "VALIDATION_ERROR");
            
        } catch (TechnicalException e) {
            // Technical errors → Retry with backoff
            handleTechnicalError(message, routingKey, e);
            
        } catch (Exception e) {
            // Unknown errors → treat as technical, retry
            log.error("Unexpected error processing message: routingKey={}, error={}", 
                    routingKey, e.getMessage(), e);
            handleTechnicalError(message, routingKey, 
                    new TechnicalException("Unexpected error: " + e.getMessage(), e));
        }
    }

    /**
     * Parse raw JSON payload.
     */
    private Map<String, Object> parseJson(String messageBody) {
        try {
            return objectMapper.readValue(messageBody, new TypeReference<>() {});
        } catch (JsonProcessingException e) {
            throw new ValidationException("Invalid JSON: " + e.getMessage(), e);
        }
    }

    /**
     * Parse message body to DTO.
     */
    private AuditEventDto parseDto(String messageBody) {
        try {
            return objectMapper.readValue(messageBody, AuditEventDto.class);
        } catch (JsonProcessingException e) {
            throw new ValidationException("Failed to parse audit event: " + e.getMessage(), e);
        }
    }

    /**
     * Validate DTO using Jakarta Validation.
     */
    private void validateDto(AuditEventDto dto, String routingKey) {
        Set<ConstraintViolation<AuditEventDto>> violations = validator.validate(dto);
        
        if (!violations.isEmpty()) {
            StringBuilder errorMsg = new StringBuilder("Validation failed: ");
            violations.forEach(v -> errorMsg
                    .append(v.getPropertyPath())
                    .append(" ")
                    .append(v.getMessage())
                    .append("; "));
            
            UUID eventId = dto != null ? dto.getEventId() : null;
            log.error("Validation error: eventId={}, routingKey={}, errors={}", 
                    eventId, routingKey, errorMsg);
            
            throw new ValidationException(errorMsg.toString());
        }
    }

    /**
     * Save event to database.
     */
    private void saveEvent(AuditEventDto dto, Map<String, Object> rawPayload) {
        try {
            Optional<AuditEventResponse> result = auditEventService.saveEvent(dto, rawPayload);

            if (result.isPresent()) {
                log.info("Audit event stored: eventId={}, action={}, entity={}/{}", 
                        dto.getEventId(), 
                        dto.getAction(), 
                        dto.getEntity().getType(), 
                        dto.getEntity().getId());
            } else {
                log.info("Duplicate audit event ignored: eventId={}", dto.getEventId());
            }
            
        } catch (DataAccessException e) {
            // Database errors are technical/transient
            throw new TechnicalException("Database error: " + e.getMessage(), e);
        }
    }

    /**
     * Handle technical errors with retry logic.
     */
    private void handleTechnicalError(Message message, String routingKey, TechnicalException e) {
        int attempt = retryService.getAttempt(message);
        
        if (retryService.shouldRetry(message)) {
            int nextDelay = RetryService.getRetryDelayMs(attempt + 1);
            log.warn("Technical error, scheduling retry: routingKey={}, attempt={}, nextDelayMs={}, error={}",
                    routingKey, attempt, nextDelay, e.getMessage());
            retryService.sendToRetry(message, e.getMessage());
        } else {
            log.error("Max retries exceeded, sending to DLQ: routingKey={}, attempts={}, error={}",
                    routingKey, attempt, e.getMessage());
            retryService.sendToDlq(message, e.getMessage(), "MAX_RETRIES_EXCEEDED");
        }
    }
}
