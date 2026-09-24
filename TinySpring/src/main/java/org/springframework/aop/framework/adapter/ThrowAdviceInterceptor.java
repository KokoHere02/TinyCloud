package org.springframework.aop.framework.adapter;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;

import org.springframework.aop.AfterAdvice;
import org.springframework.aop.MethodThrowsAdvice;

/**
 * @author hch
 * @date 2026/9/24
 */
public class ThrowAdviceInterceptor implements MethodInterceptor, AfterAdvice {

	private MethodThrowsAdvice advice;

	public ThrowAdviceInterceptor() {
	}

	public ThrowAdviceInterceptor(MethodThrowsAdvice advice) {
		this.advice = advice;
	}

	public void setAdvice(MethodThrowsAdvice advice) {
		this.advice = advice;
	}

	@Override
	public Object invoke(MethodInvocation invocation) throws Throwable {
		try {
			return invocation.proceed();
		} catch (Exception e) {
			advice.throwsHandle(e,
				invocation.getMethod(),
				invocation.getArguments(),
				invocation.getThis()
			);
			throw e;
		}
	}

}