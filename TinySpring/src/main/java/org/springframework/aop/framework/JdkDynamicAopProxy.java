package org.springframework.aop.framework;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;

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
		Object target = advisedSupport.getTargetSource().getTarget();
		Class<?> targetClass = target.getClass();
		Object retVal = null;
		List<Object> chain = this.advisedSupport.getInterceptorsAndDynamicInterceptionAdvice(method, targetClass);
		if (chain == null || chain.isEmpty()) {
			try {
				return method.invoke(target, args);
			} catch (InvocationTargetException e) {
				throw e.getTargetException();
			}
		} else {
			MethodInvocation methodInvocation =
				new ReflectiveMethodInvocation(target, method, args, proxy, targetClass, chain);
			retVal = methodInvocation.proceed();
		}
		return retVal;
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