package org.springframework.transaction.interceptor;

import java.util.List;
import java.util.Objects;

/**
 * @author hch
 * @date 2026/10/11
 */
public class DefaultTransactionAttribute implements TransactionAttribute {

	private String name;
	private int timeout = TIMEOUT_DEFAULT;
	private final List<Class<? extends Throwable>> rollbackFor;
	private final List<Class<? extends Throwable>> noRollbackFor;

	public DefaultTransactionAttribute() {
		this.rollbackFor = List.of();
		this.noRollbackFor = List.of();
	}

	public DefaultTransactionAttribute(Class<? extends Throwable>[] rollbackFor, Class<? extends Throwable>[] noRollbackFor) {
		this.rollbackFor = List.of(rollbackFor);
		this.noRollbackFor = List.of(noRollbackFor);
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
