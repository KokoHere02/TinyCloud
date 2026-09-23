package org.springframework.aop;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.aopalliance.intercept.MethodInterceptor;

import org.springframework.aop.framework.AdvisorChainFactory;
import org.springframework.aop.framework.DefaultAdvisorChainFactory;

/**
 * @author hch
 * @date 2026/9/19
 */
public class AdvisedSupport {

	private boolean proxyTargetClass = false;

	private TargetSource targetSource;

	private MethodInterceptor methodInterceptor;

	private MethodMatcher methodMatcher;

	private transient Map<Integer, List<Object>> methodCache;

	private List<Advisor> advisors = new ArrayList<>();

	AdvisorChainFactory advisorChainFactory = new DefaultAdvisorChainFactory();

	public AdvisedSupport() {
		this.methodCache = new ConcurrentHashMap<>(32);
	}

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

	public void setAdvisors(List<Advisor> advisors) {
		this.advisors = advisors;
	}

	public List<Object> getInterceptorsAndDynamicInterceptionAdvice(Method method, Class<?> targetClass) {
		Integer cacheKey = method.hashCode();
		List<Object> cached = this.methodCache.get(cacheKey);
		if (cached == null) {
			cached = this.advisorChainFactory.getInterceptorsAndDynamicInterceptionAdvice(
				this, method, targetClass
			);
			this.methodCache.put(cacheKey, cached);
		}
		return cached;
	}

}