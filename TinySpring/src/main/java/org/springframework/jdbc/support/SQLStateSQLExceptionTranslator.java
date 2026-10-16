package org.springframework.jdbc.support;

import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.SQLSyntaxErrorException;
import java.sql.SQLTimeoutException;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.UncategorizedSQLException;

public class SQLStateSQLExceptionTranslator implements SQLExceptionTranslator {
    @Override
    public DataAccessException translate(String task, SQLException exception) {
        String state = exception.getSQLState();
        String message = task + "; SQLState=" + state + "; errorCode="
            + exception.getErrorCode() + "; " + exception.getMessage();
        if (exception instanceof SQLTimeoutException) {
            return new QueryTimeoutException(message, exception);
        }
        // 23505 is the duplicate-key state used by H2 and PostgreSQL; MySQL uses 23000/1062.
        if ("23505".equals(state) || ("23000".equals(state) && exception.getErrorCode() == 1062)) {
            return new DuplicateKeyException(message, exception);
        }
        if (exception instanceof SQLIntegrityConstraintViolationException
                || (state != null && state.startsWith("23"))) {
            return new DataIntegrityViolationException(message, exception);
        }
        if (exception instanceof SQLSyntaxErrorException
                || (state != null && state.startsWith("42"))) {
            return new BadSqlGrammarException(message, exception);
        }
        return new UncategorizedSQLException(message, exception);
    }
}
