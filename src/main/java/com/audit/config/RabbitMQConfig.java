package com.audit.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * RabbitMQ configuration for Audit Log Service.
 * 
 * Topology:
 * - audit.events.x (topic exchange) → audit.events.q (main queue)
 * - On error: message → retry queue with TTL → back to main exchange
 * - After max retries: message → audit.events.dlq
 * 
 * Retry delays: 1s, 2s, 5s, 10s, 30s
 */
@Configuration
public class RabbitMQConfig {

    // ==========================================
    // Exchange names
    // ==========================================
    public static final String AUDIT_EXCHANGE = "audit.events.x";
    public static final String AUDIT_DLX_EXCHANGE = "audit.events.dlx";
    public static final String AUDIT_RETRY_EXCHANGE = "audit.events.retry.x";

    // ==========================================
    // Queue names
    // ==========================================
    public static final String AUDIT_QUEUE = "audit.events.q";
    public static final String AUDIT_DLQ = "audit.events.dlq";
    
    // Retry queues with different TTLs
    public static final String RETRY_QUEUE_1 = "audit.events.retry.1.q";  // 1s
    public static final String RETRY_QUEUE_2 = "audit.events.retry.2.q";  // 2s
    public static final String RETRY_QUEUE_3 = "audit.events.retry.3.q";  // 5s
    public static final String RETRY_QUEUE_4 = "audit.events.retry.4.q";  // 10s
    public static final String RETRY_QUEUE_5 = "audit.events.retry.5.q";  // 30s

    // TTL values in milliseconds
    public static final int RETRY_TTL_1 = 1000;   // 1 second
    public static final int RETRY_TTL_2 = 2000;   // 2 seconds
    public static final int RETRY_TTL_3 = 5000;   // 5 seconds
    public static final int RETRY_TTL_4 = 10000;  // 10 seconds
    public static final int RETRY_TTL_5 = 30000;  // 30 seconds

    // ==========================================
    // Routing key patterns
    // ==========================================
    public static final String ROUTING_KEY_PATTERN = "audit.#";
    public static final String RETRY_ROUTING_KEY = "retry";

    /**
     * Get retry queue name by attempt number.
     */
    public static String getRetryQueueName(int attempt) {
        return switch (attempt) {
            case 1 -> RETRY_QUEUE_1;
            case 2 -> RETRY_QUEUE_2;
            case 3 -> RETRY_QUEUE_3;
            case 4 -> RETRY_QUEUE_4;
            default -> RETRY_QUEUE_5;
        };
    }

    // ==========================================
    // Exchanges
    // ==========================================

    /**
     * Main audit events exchange (topic type).
     * Producers publish audit events here with routing keys like:
     * - audit.booking.created
     * - audit.resource.updated
     */
    @Bean
    public TopicExchange auditExchange() {
        return ExchangeBuilder
                .topicExchange(AUDIT_EXCHANGE)
                .durable(true)
                .build();
    }

    /**
     * Dead Letter Exchange for failed messages.
     */
    @Bean
    public DirectExchange auditDlxExchange() {
        return ExchangeBuilder
                .directExchange(AUDIT_DLX_EXCHANGE)
                .durable(true)
                .build();
    }

    /**
     * Retry exchange - messages from retry queues go back here.
     */
    @Bean
    public DirectExchange auditRetryExchange() {
        return ExchangeBuilder
                .directExchange(AUDIT_RETRY_EXCHANGE)
                .durable(true)
                .build();
    }

    // ==========================================
    // Queues
    // ==========================================

    /**
     * Main audit events queue.
     * Messages that fail processing will be sent to retry queues.
     */
    @Bean
    public Queue auditQueue() {
        return QueueBuilder
                .durable(AUDIT_QUEUE)
                .build();
    }

    /**
     * Dead Letter Queue for permanently failed messages.
     */
    @Bean
    public Queue auditDlq() {
        return QueueBuilder
                .durable(AUDIT_DLQ)
                .build();
    }

    // ==========================================
    // Retry Queues with TTL
    // ==========================================

    /**
     * Retry queue 1 - 1 second delay.
     */
    @Bean
    public Queue retryQueue1() {
        return QueueBuilder
                .durable(RETRY_QUEUE_1)
                .withArgument("x-dead-letter-exchange", AUDIT_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", "audit.retry")
                .withArgument("x-message-ttl", RETRY_TTL_1)
                .build();
    }

    /**
     * Retry queue 2 - 2 seconds delay.
     */
    @Bean
    public Queue retryQueue2() {
        return QueueBuilder
                .durable(RETRY_QUEUE_2)
                .withArgument("x-dead-letter-exchange", AUDIT_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", "audit.retry")
                .withArgument("x-message-ttl", RETRY_TTL_2)
                .build();
    }

    /**
     * Retry queue 3 - 5 seconds delay.
     */
    @Bean
    public Queue retryQueue3() {
        return QueueBuilder
                .durable(RETRY_QUEUE_3)
                .withArgument("x-dead-letter-exchange", AUDIT_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", "audit.retry")
                .withArgument("x-message-ttl", RETRY_TTL_3)
                .build();
    }

    /**
     * Retry queue 4 - 10 seconds delay.
     */
    @Bean
    public Queue retryQueue4() {
        return QueueBuilder
                .durable(RETRY_QUEUE_4)
                .withArgument("x-dead-letter-exchange", AUDIT_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", "audit.retry")
                .withArgument("x-message-ttl", RETRY_TTL_4)
                .build();
    }

    /**
     * Retry queue 5 - 30 seconds delay.
     */
    @Bean
    public Queue retryQueue5() {
        return QueueBuilder
                .durable(RETRY_QUEUE_5)
                .withArgument("x-dead-letter-exchange", AUDIT_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", "audit.retry")
                .withArgument("x-message-ttl", RETRY_TTL_5)
                .build();
    }

    // ==========================================
    // Bindings
    // ==========================================

    /**
     * Bind main queue to exchange with pattern audit.#
     * This will receive all messages with routing keys starting with "audit."
     */
    @Bean
    public Binding auditQueueBinding(Queue auditQueue, TopicExchange auditExchange) {
        return BindingBuilder
                .bind(auditQueue)
                .to(auditExchange)
                .with(ROUTING_KEY_PATTERN);
    }

    /**
     * Bind DLQ to DLX exchange.
     */
    @Bean
    public Binding auditDlqBinding(Queue auditDlq, DirectExchange auditDlxExchange) {
        return BindingBuilder
                .bind(auditDlq)
                .to(auditDlxExchange)
                .with("dlq");
    }

    /**
     * Declarables for all retry queue bindings.
     * Retry queues don't need bindings - messages are sent directly by queue name.
     * After TTL expires, they go to AUDIT_EXCHANGE with routing key "audit.retry".
     */
    @Bean
    public Declarables retryDeclarables() {
        return new Declarables(
                retryQueue1(),
                retryQueue2(),
                retryQueue3(),
                retryQueue4(),
                retryQueue5()
        );
    }

    // ==========================================
    // Message Converter
    // ==========================================

    /**
     * JSON message converter for RabbitMQ messages.
     * Uses the configured ObjectMapper with Java 8 Time support.
     */
    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    /**
     * RabbitTemplate with JSON converter.
     */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         MessageConverter jsonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter);
        return template;
    }
}
