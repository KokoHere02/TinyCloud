package org.springframework.jdbc;

public class BadSqlGrammarException extends org.springframework.dao.DataAccessException {
    public BadSqlGrammarException(String message) {
        super(message);
    }

    public BadSqlGrammarException(String message, Throwable cause) {
        super(message, cause);
    }
}
