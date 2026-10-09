package org.springframework.transaction;

/**
 * @author hch
 * @date 2026/10/9
 */
public interface TransactionStatus {

	boolean isNewTransaction();

	void setRollbackOnly();

	boolean isRollbackOnly();

	boolean isCompleted();
}
