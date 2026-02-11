package com.audit.exception;

/**
 * Exception for validation errors (invalid JSON, missing required fields).
 * Messages with this exception go directly to DLQ without retry.
 */
public class ValidationException extends RuntimeException {
    
    public ValidationException(String message) {
        super(message);
    }
    
    public ValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
