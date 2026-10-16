package org.springframework.dao;

public class DuplicateKeyException extends DataIntegrityViolationException {
    public DuplicateKeyException(String message) {
        super(message);
    }

    public DuplicateKeyException(String message, Throwable cause) {
        super(message, cause);
    }
}
