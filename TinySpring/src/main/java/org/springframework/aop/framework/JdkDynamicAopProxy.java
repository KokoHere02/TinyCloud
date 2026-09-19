package org.springframework.aop.framework;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import org.aopalliance.intercept.MethodInterceptor;

import org.springframework.aop.AdvisedSupport;

/**
 * @author hch
 * @date 2026/9/19
 */
public class JdkDynamicAopProxy implements AopProxy, InvocationHandler {

	private final AdvisedSupport advisedSupport;

	public JdkDynamicAopProxy(AdvisedSupport advisedSupport) {
		this.advisedSupport = advisedSupport;
	}

	@Override
	public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
		if (advisedSupport.getMethodMatcher().matcher(
			advisedSupport.getTargetSource().getClass(),
			method)
		) {
			MethodInterceptor interceptor = advisedSupport.getMethodInterceptor();
			return interceptor.invoke(new ReflectiveMethodInvocation(
				advisedSupport.getTargetSource().getTarget(),
				method,
				args)
			);
		}
		return method.invoke(advisedSupport.getTargetSource().getTarget(), args);
	}

	@Override
	public Object getProxy() {
		return Proxy.newProxyInstance(
			this.getClass().getClassLoader(),
			advisedSupport.getTargetSource().getTargetClass(),
			this
		);
	}
}