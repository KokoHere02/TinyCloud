package org.springframework.transaction;

/**
 * @author hch
 * @date 2026/10/9
 */
public interface SavepointManager {

	Object createSavepoint() throws TransactionException;

	void rollbackToSavepoint(Object savepoint) throws TransactionException;

	void releaseSavepoint(Object savepoint) throws TransactionException;
}
