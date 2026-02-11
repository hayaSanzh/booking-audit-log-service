package com.audit.rabbitmq;

import com.audit.config.RabbitMQConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Service for handling message retry logic with exponential backoff.
 * 
 * Retry strategy:
 * - Attempt 1: immediate
 * - Attempt 2: 1 second delay
 * - Attempt 3: 2 seconds delay
 * - Attempt 4: 5 seconds delay
 * - Attempt 5: 10 seconds delay
 * - Attempt 6: 30 seconds delay
 * - After max attempts: send to DLQ
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RetryService {

    public static final String HEADER_ATTEMPT = "x-attempt";
    public static final String HEADER_ORIGINAL_ROUTING_KEY = "x-original-routing-key";
    public static final String HEADER_FIRST_FAILURE_TIME = "x-first-failure-time";
    public static final String HEADER_LAST_ERROR = "x-last-error";

    private final RabbitTemplate rabbitTemplate;

    @Value("${audit.retry.max-attempts:5}")
    private int maxAttempts;

    /**
     * Get current attempt number from message headers.
     */
    public int getAttempt(Message message) {
        Object attemptHeader = message.getMessageProperties().getHeader(HEADER_ATTEMPT);
        if (attemptHeader == null) {
            return 1;
        }
        return ((Number) attemptHeader).intValue();
    }

    /**
     * Check if message should be retried.
     */
    public boolean shouldRetry(Message message) {
        int attempt = getAttempt(message);
        return attempt < maxAttempts;
    }

    /**
     * Send message to appropriate retry queue based on attempt number.
     */
    public void sendToRetry(Message originalMessage, String errorMessage) {
        int currentAttempt = getAttempt(originalMessage);
        int nextAttempt = currentAttempt + 1;

        if (nextAttempt > maxAttempts) {
            log.warn("Max retry attempts ({}) reached, sending to DLQ", maxAttempts);
            sendToDlq(originalMessage, errorMessage, "Max attempts exceeded");
            return;
        }

        String retryQueue = RabbitMQConfig.getRetryQueueName(nextAttempt);
        String originalRoutingKey = getOriginalRoutingKey(originalMessage);

        Message retryMessage = MessageBuilder
                .fromMessage(originalMessage)
                .setHeader(HEADER_ATTEMPT, nextAttempt)
                .setHeader(HEADER_ORIGINAL_ROUTING_KEY, originalRoutingKey)
                .setHeader(HEADER_LAST_ERROR, truncateError(errorMessage))
                .setHeader(HEADER_FIRST_FAILURE_TIME, getFirstFailureTime(originalMessage))
                .build();

        log.info("Sending message to retry queue: queue={}, attempt={}/{}, routingKey={}",
                retryQueue, nextAttempt, maxAttempts, originalRoutingKey);

        rabbitTemplate.send(retryQueue, retryMessage);
    }

    /**
     * Send message directly to DLQ.
     */
    public void sendToDlq(Message originalMessage, String errorMessage, String reason) {
        int attempt = getAttempt(originalMessage);
        String originalRoutingKey = getOriginalRoutingKey(originalMessage);

        Message dlqMessage = MessageBuilder
                .fromMessage(originalMessage)
                .setHeader(HEADER_ATTEMPT, attempt)
                .setHeader(HEADER_ORIGINAL_ROUTING_KEY, originalRoutingKey)
                .setHeader(HEADER_LAST_ERROR, truncateError(errorMessage))
                .setHeader(HEADER_FIRST_FAILURE_TIME, getFirstFailureTime(originalMessage))
                .setHeader("x-dlq-reason", reason)
                .setHeader("x-dlq-time", System.currentTimeMillis())
                .build();

        log.warn("Sending message to DLQ: reason={}, attempt={}, routingKey={}",
                reason, attempt, originalRoutingKey);

        rabbitTemplate.send(RabbitMQConfig.AUDIT_DLQ, dlqMessage);
    }

    /**
     * Get original routing key, preserving it across retries.
     */
    private String getOriginalRoutingKey(Message message) {
        MessageProperties props = message.getMessageProperties();
        String stored = props.getHeader(HEADER_ORIGINAL_ROUTING_KEY);
        if (stored != null) {
            return stored;
        }
        return props.getReceivedRoutingKey();
    }

    /**
     * Get first failure time, preserving it across retries.
     */
    private long getFirstFailureTime(Message message) {
        Object stored = message.getMessageProperties().getHeader(HEADER_FIRST_FAILURE_TIME);
        if (stored != null) {
            return ((Number) stored).longValue();
        }
        return System.currentTimeMillis();
    }

    /**
     * Truncate error message for header storage.
     */
    private String truncateError(String error) {
        if (error == null) return "Unknown error";
        return error.length() > 500 ? error.substring(0, 500) + "..." : error;
    }

    /**
     * Get TTL for retry queue (for logging/monitoring).
     */
    public static int getRetryDelayMs(int attempt) {
        return switch (attempt) {
            case 1 -> 1000;   // 1 second
            case 2 -> 2000;   // 2 seconds
            case 3 -> 5000;   // 5 seconds
            case 4 -> 10000;  // 10 seconds
            case 5 -> 30000;  // 30 seconds
            default -> 30000;
        };
    }
}
