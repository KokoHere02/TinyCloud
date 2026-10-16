package org.springframework.jdbc.support;

import java.sql.SQLException;
import org.springframework.dao.DataAccessException;

public interface SQLExceptionTranslator {
    DataAccessException translate(String task, SQLException exception);
}
