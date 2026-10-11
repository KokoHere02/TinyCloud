package org.springframework.transaction.annotation;

import java.lang.reflect.Method;

import org.springframework.transaction.interceptor.DefaultTransactionAttribute;
import org.springframework.transaction.interceptor.TransactionAttribute;

/**
 * @author hch
 * @date 2026/10/11
 */
public class AnnotationTransactionAttributeSource {

	public TransactionAttribute getTransactionAttribute(
		Method method,
		Class<?> targetClass
	) {
		Method specificMethod;
		try {
			specificMethod = targetClass.getMethod(method.getName(), method.getParameterTypes());
		} catch (NoSuchMethodException e) {
			specificMethod = method;
		}
		Transactional tx = specificMethod.getAnnotation(Transactional.class);
		if (tx != null) {
			return new DefaultTransactionAttribute(tx.rollbackFor(), tx.noRollbackFor());
		}

		tx = targetClass.getAnnotation(Transactional.class);
		if (tx != null) {
			return new DefaultTransactionAttribute(tx.rollbackFor(), tx.noRollbackFor());
		}

		if (!specificMethod.equals(method)) {
			tx = method.getAnnotation(Transactional.class);
			if (tx != null) {
				return new DefaultTransactionAttribute(tx.rollbackFor(), tx.noRollbackFor());
			}
		}
		tx = method.getDeclaringClass()
			.getAnnotation(Transactional.class);
		tx = method.getDeclaringClass().getAnnotation(Transactional.class);
		return tx != null
			? new DefaultTransactionAttribute(tx.rollbackFor(), tx.noRollbackFor())
			: null;
	}

}