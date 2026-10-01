package org.batis.plugin;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

public record Invocation(
	Object target,
	Method method,
	Object[] args
) {
	public Object proceed() throws Throwable {
		try {
			return method.invoke(target, args);
		} catch (InvocationTargetException e) {
			throw e.getCause();
		}
	}
}
