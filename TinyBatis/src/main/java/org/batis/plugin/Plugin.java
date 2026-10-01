package org.batis.plugin;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import org.batis.executor.Executor;

/**
 * @author hch
 * @date 2026/10/1
 */
public class Plugin implements InvocationHandler {

	private final Executor target;
	private Interceptor interceptor;

	public Plugin(Executor target, Interceptor interceptor) {
		this.target = target;
		this.interceptor = interceptor;
	}

	public static Executor wrap(Executor executor, Interceptor interceptor) {
		return (Executor) Proxy.newProxyInstance(
			Executor.class.getClassLoader(),
			new Class[]{Executor.class},
			new Plugin(executor, interceptor)
			);
	}

	@Override
	public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
		Invocation invocation = new Invocation(target, method, args);
		boolean intercepted = method.getDeclaringClass() == Executor.class
			&& (method.getName().equals("query")) || method.getName().equals("update");
		if (intercepted) {
			return interceptor.intercept(invocation);
		}
		return invocation.proceed();
	}

}