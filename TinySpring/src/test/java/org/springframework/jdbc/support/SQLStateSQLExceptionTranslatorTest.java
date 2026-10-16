package org.springframework.jdbc.support;

import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.SQLSyntaxErrorException;
import java.sql.SQLTimeoutException;
import org.junit.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.UncategorizedSQLException;

import static org.junit.Assert.*;

public class SQLStateSQLExceptionTranslatorTest {
    private final SQLExceptionTranslator translator = new SQLStateSQLExceptionTranslator();

    @Test
    public void duplicateKeysAreMoreSpecificIntegrityViolations() {
        assertTranslation(DuplicateKeyException.class, new SQLException("duplicate", "23505"));
        assertTranslation(DuplicateKeyException.class, new SQLException("duplicate", "23000", 1062));
        assertTrue(translator.translate("insert", new SQLException("duplicate", "23505"))
            instanceof DataIntegrityViolationException);
    }

    @Test
    public void otherIntegrityViolationsAreNotMisclassifiedAsDuplicateKeys() {
        assertTranslation(DataIntegrityViolationException.class, new SQLException("null", "23502"));
        assertTranslation(DataIntegrityViolationException.class, new SQLException("foreign key", "23000", 1452));
        assertTranslation(DataIntegrityViolationException.class, new SQLIntegrityConstraintViolationException("constraint"));
    }

    @Test
    public void syntaxAndMissingTableStatesHaveGrammarClassification() {
        assertTranslation(BadSqlGrammarException.class, new SQLException("missing table", "42S02"));
        assertTranslation(BadSqlGrammarException.class, new SQLSyntaxErrorException("syntax"));
    }

    @Test
    public void jdbcTimeoutIsRecognizedWithoutSqlState() {
        assertTranslation(QueryTimeoutException.class, new SQLTimeoutException("timed out"));
    }

    @Test
    public void unknownAndMissingStatesFallBackWithoutLosingCause() {
        assertTranslation(UncategorizedSQLException.class, new SQLException("unknown", "ZZ999", 7));
        assertTranslation(UncategorizedSQLException.class, new SQLException("unknown"));
    }

    private void assertTranslation(Class<? extends DataAccessException> type, SQLException original) {
        DataAccessException translated = translator.translate("test operation", original);
        assertEquals(type, translated.getClass());
        assertSame(original, translated.getCause());
        assertTrue(translated.getMessage().contains("test operation"));
        assertTrue(translated.getMessage().contains(original.getMessage()));
        assertTrue(translated.getMessage().contains("errorCode=" + original.getErrorCode()));
    }
}
