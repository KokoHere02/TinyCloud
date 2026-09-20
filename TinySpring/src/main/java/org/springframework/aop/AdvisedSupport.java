package org.springframework.aop;

import java.util.ArrayList;
import java.util.List;

import org.aopalliance.intercept.MethodInterceptor;

/**
 * @author hch
 * @date 2026/9/19
 */
public class AdvisedSupport {

	private boolean proxyTargetClass = false;

	private TargetSource targetSource;

	private MethodInterceptor methodInterceptor;

	private MethodMatcher methodMatcher;

	private List<Advisor> advisors = new ArrayList<>();

	public boolean isProxyTargetClass() {
		return proxyTargetClass;
	}

	public List<Advisor> getAdvisors() {
		return advisors;
	}

	public void addAdvisor(Advisor advisor) {
		advisors.add(advisor);
	}

	public void setProxyTargetClass(boolean proxyTargetClass) {
		this.proxyTargetClass = proxyTargetClass;
	}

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