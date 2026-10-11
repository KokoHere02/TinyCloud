package org.springframework.transaction.interceptor;

import java.lang.reflect.Method;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;

/**
 * @author hch
 * @date 2026/10/11
 */
public class TransactionInterceptor implements MethodInterceptor {

	private final AnnotationTransactionAttributeSource attributeSource;
	private final PlatformTransactionManager transactionManager;

	public TransactionInterceptor(
		AnnotationTransactionAttributeSource attributeSource,
		PlatformTransactionManager transactionManager) {
		this.attributeSource = attributeSource;
		this.transactionManager = transactionManager;
	}

	@Override
	public Object invoke(MethodInvocation invocation) throws Throwable {
		Method method = invocation.getMethod();
		Class<?> targetClass = invocation.getThis().getClass();
		TransactionAttribute attr =
			attributeSource.getTransactionAttribute(
				method, targetClass);
		if (attr == null) {
			return invocation.proceed();
		}
		TransactionStatus status =
			transactionManager.getTransaction();
		Object result;
		try {
			result = invocation.proceed();
		} catch (Throwable businessError) {
			try {
				if (attr.rollbackOn(businessError)) {
					transactionManager.rollback(status);
				} else {
					transactionManager.commit(status);
				}
			} catch (Throwable completionError) {
				if (completionError != businessError) {
					businessError.addSuppressed(completionError);
				}
			}
			throw businessError;
		}

		transactionManager.commit(status);
		return result;
	}

}