package org.springframework.transaction.support;

import org.springframework.transaction.TransactionStatus;

/**
 * @author hch
 * @date 2026/10/9
 */
public class SimpleTransactionStatus implements TransactionStatus {

	private boolean rollbackOnly = false;
	private boolean completed = false;
	private final boolean newTransaction;


	public SimpleTransactionStatus() {
		this(true);
	}


	public SimpleTransactionStatus(boolean newTransaction) {
		this.newTransaction = newTransaction;
	}


	@Override
	public boolean isNewTransaction() {
		return newTransaction;
	}

	@Override
	public void setRollbackOnly() {
		if (completed) {
			throw new IllegalStateException("Transaction is already completed");
		}
		rollbackOnly = true;
	}

	@Override
	public boolean isRollbackOnly() {
		return rollbackOnly;
	}

	@Override
	public boolean isCompleted() {
		return completed;
	}

	public void setCompleted() {
		completed = true;
	}

}
