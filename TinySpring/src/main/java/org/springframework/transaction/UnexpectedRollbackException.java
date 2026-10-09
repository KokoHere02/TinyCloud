package org.springframework.transaction;

/** Raised when commit encounters a rollback-only marker from a participating transaction. */
public class UnexpectedRollbackException extends TransactionException {
	public UnexpectedRollbackException(String message) {
		super(message);
	}
}
