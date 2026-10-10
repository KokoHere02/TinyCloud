package org.springframework.transaction.support;

import java.io.Flushable;

/**
 * @author hch
 * @date 2026/10/10
 */
public interface TransactionSynchronization extends Flushable {

	int STATUS_COMMITTED = 0;

	int STATUS_ROLLED_BACK = 1;

	int STATUS_UNKNOWN = 2;

	default void resume() {
	}

	default void suspend() {
	}

	default void savepoint(Object savepoint) {
	}

	default void savepointRollback(Object savepoint) {
	}

	default void beforeCommit(boolean readOnly) {
	}

	default void beforeCompletion() {
	}

	default void afterCommit() {
	}

	default void afterCompletion(int status) {
	}

	@Override
	default void flush() {
	}

}
