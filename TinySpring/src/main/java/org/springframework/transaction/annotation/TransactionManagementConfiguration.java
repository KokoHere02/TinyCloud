package org.springframework.transaction.annotation;

import org.springframework.aop.DefaultAdvisorAutoProxyCreator;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.interceptor.TransactionAttributeSourceAdvisor;
import org.springframework.transaction.interceptor.TransactionInterceptor;

/**
 * @author hch
 * @date 2026/10/16
 */
public class TransactionManagementConfiguration {

	@Bean
	public AnnotationTransactionAttributeSource transactionAttributeSource() {
		return new AnnotationTransactionAttributeSource();
	}

	@Bean
	public TransactionInterceptor transactionInterceptor(
		AnnotationTransactionAttributeSource source,
		PlatformTransactionManager manager) {
		return new TransactionInterceptor(source, manager);
	}

	@Bean
	public TransactionAttributeSourceAdvisor transactionAdvisor(
		TransactionInterceptor interceptor) {
		return new TransactionAttributeSourceAdvisor(interceptor);
	}

	@Bean
	public static DefaultAdvisorAutoProxyCreator autoProxyCreator() {
		return new DefaultAdvisorAutoProxyCreator();
	}


}