package org.springframework.transaction;

/**
 * @author hch
 * @date 2026/10/9
 */
public interface PlatformTransactionManager extends TransactionManager {

	TransactionStatus getTransaction(TransactionDefinition definition);

	void commit(TransactionStatus status);

	void rollback(TransactionStatus status);
}
