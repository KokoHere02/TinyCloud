package org.springframework.jdbc;

public class CannotGetJdbcConnectionException extends RuntimeException {
	public CannotGetJdbcConnectionException(String message) {
		super(message);
	}

	public CannotGetJdbcConnectionException(String message, Throwable e) {
		super(message, e);
	}

}
