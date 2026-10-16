package org.springframework.dao;

public class QueryTimeoutException extends DataAccessException {
    public QueryTimeoutException(String message) {
        super(message);
    }

    public QueryTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
