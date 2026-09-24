package org.springframework.aop.framework;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import org.aopalliance.intercept.MethodInterceptor;

import org.springframework.aop.AdvisedSupport;
import org.springframework.aop.Advisor;
import org.springframework.aop.AfterReturningAdvice;
import org.springframework.aop.MethodBeforeAdvice;
import org.springframework.aop.MethodMatcher;
import org.springframework.aop.MethodThrowsAdvice;
import org.springframework.aop.PointcutAdvisor;
import org.springframework.aop.framework.adapter.AfterReturningAdviceInterceptor;
import org.springframework.aop.framework.adapter.MethodBeforeAdviceInterceptor;
import org.springframework.aop.framework.adapter.ThrowAdviceInterceptor;

/**
 * @author hch
 * @date 2026/9/23
 */
public class DefaultAdvisorChainFactory implements AdvisorChainFactory {

	@Override
	public List<Object> getInterceptorsAndDynamicInterceptionAdvice(AdvisedSupport config, Method method, Class<?> targetClass) {
		Advisor[] advisors = config.getAdvisors().toArray(new Advisor[0]);
		ArrayList<Object> interceptorList = new ArrayList<>(advisors.length);
		Class<?> actualClass = (targetClass != null) ? targetClass : method.getDeclaringClass();
		for (Advisor advisor : advisors) {
			PointcutAdvisor pointcutAdvisor = (PointcutAdvisor) advisor;
			if (pointcutAdvisor.getPointcut().getClassFilter().matches(actualClass)) {
				MethodMatcher methodMatcher = pointcutAdvisor.getPointcut().getMethodMatcher();
				boolean match;
				match = methodMatcher.matcher(actualClass, method);
				if (match) {
					MethodInterceptor interceptor = adaptAdvice(advisor.getAdvice());
					interceptorList.add(interceptor);
				}
			}
		}
		return interceptorList;
	}

	private MethodInterceptor adaptAdvice(Object advice) {
		if (advice instanceof MethodInterceptor) {
			return (MethodInterceptor) advice;
 		}

		if (advice instanceof MethodBeforeAdvice) {
			return new MethodBeforeAdviceInterceptor((MethodBeforeAdvice) advice);
		}

		if (advice instanceof MethodThrowsAdvice) {
			return new ThrowAdviceInterceptor((MethodThrowsAdvice) advice);
		}

		if (advice instanceof AfterReturningAdvice) {
			return new AfterReturningAdviceInterceptor((AfterReturningAdvice) advice);
		}

		throw new IllegalArgumentException(
			"Unsupported advice type: "
				+ (advice == null
				? "null"
				: advice.getClass().getName())
		);
	}
}