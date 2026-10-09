package org.springframework.transaction;

public class TransactionException extends RuntimeException {
	public TransactionException(String message) {
		super(message);
	}

	public TransactionException(String message, Throwable e) {
		super(message, e);
	}

}
