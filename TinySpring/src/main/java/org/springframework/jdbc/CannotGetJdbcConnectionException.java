package org.springframework.jdbc;

public class CannotGetJdbcConnectionException extends org.springframework.dao.DataAccessException {
	public CannotGetJdbcConnectionException(String message) {
		super(message);
	}

	public CannotGetJdbcConnectionException(String message, Throwable e) {
		super(message, e);
	}

}
