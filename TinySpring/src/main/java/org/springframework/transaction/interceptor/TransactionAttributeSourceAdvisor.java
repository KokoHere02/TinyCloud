package org.springframework.transaction.interceptor;

import org.aopalliance.aop.Advice;

import org.springframework.aop.Pointcut;
import org.springframework.aop.PointcutAdvisor;
import org.springframework.beans.factory.InitializingBean;

import java.util.Objects;

/**
 * @author hch
 * @date 2026/10/11
 */
public class TransactionAttributeSourceAdvisor implements PointcutAdvisor, InitializingBean {

	private TransactionAttributeSourcePointcut pointcut = new TransactionAttributeSourcePointcut();
	private TransactionInterceptor advice;

	public TransactionAttributeSourceAdvisor() {
	}

	public TransactionAttributeSourceAdvisor(TransactionInterceptor advice) {
		setAdvice(advice);
	}

	public void setAdvice(Advice advice) {
		if (!(advice instanceof TransactionInterceptor interceptor)) {
			throw new IllegalArgumentException("Advice must be a TransactionInterceptor");
		}
		this.advice = interceptor;
		this.pointcut.setTransactionAttributeSource(interceptor.getTransactionAttributeSource());
	}

	// Match the getter type so JavaBeans property injection finds a writable property.
	public void setAdvice(TransactionInterceptor advice) {
		setAdvice((Advice) advice);
	}

	public void setPointcut(TransactionAttributeSourcePointcut pointcut) {
		this.pointcut = Objects.requireNonNull(pointcut, "Pointcut must not be null");
		if (advice != null) {
			this.pointcut.setTransactionAttributeSource(advice.getTransactionAttributeSource());
		}
	}

	@Override
	public Pointcut getPointcut() {
		return pointcut;
	}

	@Override
	public TransactionInterceptor getAdvice() {
		if (advice == null) {
			throw new IllegalStateException("Property 'advice' must be a TransactionInterceptor");
		}
		return advice;
	}

	@Override
	public void afterPropertiesSet() {
		getAdvice();
	}

}
