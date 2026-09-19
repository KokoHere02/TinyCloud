package org.springframework.aop;

import org.aopalliance.intercept.MethodInterceptor;

/**
 * @author hch
 * @date 2026/9/19
 */
public class AdvisedSupport {

	private TargetSource targetSource;

	private MethodInterceptor methodInterceptor;

	private MethodMatcher methodMatcher;

	public void setTargetSource(TargetSource targetSource) {
		this.targetSource = targetSource;
	}

	public TargetSource getTargetSource() {
		return targetSource;
	}

	public MethodInterceptor getMethodInterceptor() {
		return methodInterceptor;
	}

	public void setMethodInterceptor(MethodInterceptor methodInterceptor) {
		this.methodInterceptor = methodInterceptor;
	}

	public MethodMatcher getMethodMatcher() {
		return methodMatcher;
	}

	public void setMethodMatcher(MethodMatcher methodMatcher) {
		this.methodMatcher = methodMatcher;
	}

}