package org.springframework.transaction.interceptor;

import java.lang.reflect.Method;

import java.util.Objects;

import org.springframework.aop.ClassFilter;
import org.springframework.aop.MethodMatcher;
import org.springframework.aop.Pointcut;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;

/**
 * @author hch
 * @date 2026/10/11
 */
public class TransactionAttributeSourcePointcut implements Pointcut, ClassFilter, MethodMatcher {

	private AnnotationTransactionAttributeSource attributeSource = new AnnotationTransactionAttributeSource();

	public void setTransactionAttributeSource(AnnotationTransactionAttributeSource attributeSource) {
		this.attributeSource = Objects.requireNonNull(attributeSource, "Transaction attribute source must not be null");
	}

	@Override
	public boolean matches(Class<?> clazz) {
		for (Method method : clazz.getMethods()) {
			if (method.getDeclaringClass() == Object.class) {
				continue;
			}
			if (attributeSource.getTransactionAttribute(method, clazz) != null) {
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean matcher(Class<?> clazz, Method method) {
		return attributeSource.getTransactionAttribute(method, clazz) != null;
	}

	@Override
	public ClassFilter getClassFilter() {
		return this;
	}

	@Override
	public MethodMatcher getMethodMatcher() {
		return this;
	}

}
