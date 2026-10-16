package org.springframework.jdbc;

public class UncategorizedSQLException extends org.springframework.dao.DataAccessException {
    public UncategorizedSQLException(String message) {
        super(message);
    }

    public UncategorizedSQLException(String message, Throwable cause) {
        super(message, cause);
    }
}
