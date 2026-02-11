package com.audit.exception;

/**
 * Exception for technical/transient errors (DB down, network issues).
 * Messages with this exception should be retried.
 */
public class TechnicalException extends RuntimeException {
    
    public TechnicalException(String message) {
        super(message);
    }
    
    public TechnicalException(String message, Throwable cause) {
        super(message, cause);
    }
}
