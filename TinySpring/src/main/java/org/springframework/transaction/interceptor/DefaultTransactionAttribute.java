package org.springframework.transaction.interceptor;

import java.util.List;
import java.util.Objects;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;

/**
 * @author hch
 * @date 2026/10/11
 */
public class DefaultTransactionAttribute implements TransactionAttribute {

	private String name;
	private int timeout = TIMEOUT_DEFAULT;
	private final List<Class<? extends Throwable>> rollbackFor;
	private final List<Class<? extends Throwable>> noRollbackFor;
	private final int isolation;
	private final int propagation;
	private final boolean readOnly;

	public DefaultTransactionAttribute() {
		this(
			null,
			null,
			Isolation.DEFAULT.value(),
			Propagation.REQUIRED.value(),
			false,
			TIMEOUT_DEFAULT);
	}

	public DefaultTransactionAttribute(
		Class<? extends Throwable>[] rollbackFor,
		Class<? extends Throwable>[] noRollbackFor
	) {
		this(rollbackFor, noRollbackFor,
			Isolation.DEFAULT.value(),
			Propagation.REQUIRED.value(),
			false, TIMEOUT_DEFAULT);
	}

	public DefaultTransactionAttribute(
		Class<? extends Throwable>[] rollbackFor,
		Class<? extends Throwable>[] noRollbackFor,
		int isolation,
		int propagation,
		boolean readOnly,
		int timeout
	) {
		this.rollbackFor = rollbackFor != null ? List.of(rollbackFor) : List.of();
		this.noRollbackFor = noRollbackFor != null ? List.of(noRollbackFor) : List.of();
		this.isolation = isolation;
		this.propagation = propagation;
		this.readOnly = readOnly;
		this.timeout = timeout;
	}

	public DefaultTransactionAttribute(
		Class<? extends Throwable>[] rollbackFor,
		Class<? extends Throwable>[] noRollbackFor,
		Isolation isolation,
		Propagation propagation,
		boolean readOnly,
		int timeout
	) {
		this(rollbackFor, noRollbackFor, isolation.value(), propagation.value(), readOnly, timeout);
	}

	public DefaultTransactionAttribute(
		int isolation,
		int propagation,
		boolean readOnly
	) {
		this(null, null, isolation, propagation, readOnly, TIMEOUT_DEFAULT);
	}

	@Override
	public int getTimeout() {
		return timeout;
	}

	public void setTimeout(int timeout) {
		this.timeout = timeout;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	@Override
	public int getPropagationBehavior() {
		return this.propagation;
	}

	@Override
	public int getIsolationLevel() {
		return this.isolation;
	}

	@Override
	public boolean isReadOnly() {
		return this.readOnly;
	}

	@Override
	public boolean rollbackOn(Throwable ex) {
		Objects.requireNonNull(ex, "Exception must not be null");
		int rollbackDepth = nearestMatchDepth(ex.getClass(), rollbackFor);
		int noRollbackDepth = nearestMatchDepth(ex.getClass(), noRollbackFor);
		if (rollbackDepth == Integer.MAX_VALUE && noRollbackDepth == Integer.MAX_VALUE) {
			return ex instanceof RuntimeException || ex instanceof Error;
		}
		return rollbackDepth < noRollbackDepth;
	}

	private static int nearestMatchDepth(
		Class<?> exceptionType,
		List<Class<? extends Throwable>> rules
	) {
		int depth = 0;
		for (Class<?> type = exceptionType; type != null; type = type.getSuperclass()) {
			if (rules.contains(type)) {
				return depth;
			}
			depth++;
		}
		return Integer.MAX_VALUE;
	}

}
