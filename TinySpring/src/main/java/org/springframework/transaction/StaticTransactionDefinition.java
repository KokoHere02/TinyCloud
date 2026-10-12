package org.springframework.transaction;

/**
 * @author hch
 * @date 2026/10/12
 */
final class StaticTransactionDefinition implements TransactionDefinition{

	static final StaticTransactionDefinition INSTANCE = new StaticTransactionDefinition();

	private StaticTransactionDefinition() {
	}

}