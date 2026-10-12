package org.springframework.transaction.support;

import java.util.Map;

import org.springframework.transaction.TransactionDefinition;

/**
 * @author hch
 * @date 2026/10/12
 */
public class DefaultTransactionDefinition implements TransactionDefinition {

	static final Map<String, Integer> propagationConstants = Map.of(
		"PROPAGATION_REQUIRED", TransactionDefinition.PROPAGATION_REQUIRED,
		"PROPAGATION_SUPPORTS", TransactionDefinition.PROPAGATION_SUPPORTS,
		"PROPAGATION_MANDATORY", TransactionDefinition.PROPAGATION_MANDATORY,
		"PROPAGATION_REQUIRES_NEW", TransactionDefinition.PROPAGATION_REQUIRES_NEW,
		"PROPAGATION_NOT_SUPPORTED", TransactionDefinition.PROPAGATION_NOT_SUPPORTED,
		"PROPAGATION_NEVER", TransactionDefinition.PROPAGATION_NEVER,
		"PROPAGATION_NESTED", TransactionDefinition.PROPAGATION_NESTED
	);

	static final Map<String, Integer> isolationConstants = Map.of(
		"ISOLATION_DEFAULT", TransactionDefinition.ISOLATION_DEFAULT,
		"ISOLATION_READ_UNCOMMITTED", TransactionDefinition.ISOLATION_READ_UNCOMMITTED,
		"ISOLATION_READ_COMMITTED", TransactionDefinition.ISOLATION_READ_COMMITTED,
		"ISOLATION_REPEATABLE_READ", TransactionDefinition.ISOLATION_REPEATABLE_READ,
		"ISOLATION_SERIALIZABLE", TransactionDefinition.ISOLATION_SERIALIZABLE
	);

	private int propagationBehavior = PROPAGATION_REQUIRED;
	private int isolationLevel = ISOLATION_DEFAULT;
	private int timeout = TIMEOUT_DEFAULT;
	private boolean readOnly = false;
	private String name;


	public DefaultTransactionDefinition() {
	}

	public DefaultTransactionDefinition(TransactionDefinition other) {
		this.propagationBehavior = other.getPropagationBehavior();
		this.isolationLevel = other.getIsolationLevel();
		this.timeout = other.getTimeout();
		this.readOnly = other.isReadOnly();
		this.name = other.getName();
	}
	public DefaultTransactionDefinition(int propagationBehavior) {
		this.propagationBehavior = propagationBehavior;
	}

	public final void setPropagationBehaviorName(String constantName) throws IllegalArgumentException {
		this.propagationBehavior = propagationConstants.get(constantName);
	}

	public final void setPropagationBehavior(int propagationBehavior) {
		this.propagationBehavior = propagationBehavior;
	}

	@Override
	public final int getPropagationBehavior() {
		return this.propagationBehavior;
	}

	public final void setIsolationLevelName(String constantName) throws IllegalArgumentException {
		this.isolationLevel = isolationConstants.get(constantName);
	}

	public final void setIsolationLevel(int isolationLevel) {
		this.isolationLevel = isolationLevel;
	}

	@Override
	public final int getIsolationLevel() {
		return this.isolationLevel;
	}

	public final void setTimeout(int timeout) {
		if (timeout < TIMEOUT_DEFAULT) {
			throw new IllegalArgumentException("Timeout must be a non-negative integer or TIMEOUT_DEFAULT");
		}
		this.timeout = timeout;
	}

	@Override
	public final int getTimeout() {
		return this.timeout;
	}

	public final void setReadOnly(boolean readOnly) {
		this.readOnly = readOnly;
	}

	@Override
	public final boolean isReadOnly() {
		return this.readOnly;
	}

	public final void setName(String name) {
		this.name = name;
	}

	@Override
	public final String getName() {
		return this.name;
	}
}