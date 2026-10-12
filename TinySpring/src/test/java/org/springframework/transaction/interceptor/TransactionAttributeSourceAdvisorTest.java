package org.springframework.transaction.interceptor;

import java.lang.reflect.Method;

import org.aopalliance.intercept.MethodInterceptor;
import org.junit.Test;
import org.springframework.aop.TargetSource;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.junit.Assert.*;

public class TransactionAttributeSourceAdvisorTest {
	@Test
	public void missingOrInvalidAdviceIsRejectedBeforeInvocation() {
		TransactionAttributeSourceAdvisor advisor = new TransactionAttributeSourceAdvisor();
		assertThrows(IllegalStateException.class, advisor::afterPropertiesSet);
		assertThrows(IllegalStateException.class, advisor::getAdvice);
		assertThrows(IllegalArgumentException.class, () -> advisor.setAdvice(null));
		MethodInterceptor unrelated = invocation -> invocation.proceed();
		assertThrows(IllegalArgumentException.class, () -> advisor.setAdvice(unrelated));
	}

	@Test
	public void constructorSharesAttributeSourceWithPointcutAndInterceptor() {
		assertSharedSource(false, false);
	}

	@Test
	public void settingPointcutAfterAdviceKeepsSharedAttributeSource() {
		assertSharedSource(true, false);
	}

	@Test
	public void settingAdviceAfterPointcutKeepsSharedAttributeSource() {
		assertSharedSource(true, true);
	}

	private void assertSharedSource(boolean replacePointcut, boolean pointcutFirst) {
		// The custom source selects an unannotated method, so a separately created source cannot pass.
		AnnotationTransactionAttributeSource source = new AnnotationTransactionAttributeSource() {
			@Override
			public TransactionAttribute getTransactionAttribute(Method method, Class<?> targetClass) {
				return method.getName().equals("run") ? new DefaultTransactionAttribute() : null;
			}
		};
		CountingManager manager = new CountingManager();
		TransactionInterceptor interceptor = new TransactionInterceptor(source, manager);
		TransactionAttributeSourceAdvisor advisor;
		if (pointcutFirst) {
			advisor = new TransactionAttributeSourceAdvisor();
			advisor.setPointcut(new TransactionAttributeSourcePointcut());
			advisor.setAdvice(interceptor);
		} else {
			advisor = new TransactionAttributeSourceAdvisor(interceptor);
			if (replacePointcut) advisor.setPointcut(new TransactionAttributeSourcePointcut());
		}
		advisor.afterPropertiesSet();
		assertSame(interceptor, advisor.getAdvice());
		assertSame(source, interceptor.getTransactionAttributeSource());
		ProxyFactory proxyFactory = new ProxyFactory();
		proxyFactory.setTargetSource(new TargetSource(new ServiceImpl()));
		proxyFactory.addAdvisor(advisor);
		Service proxy = (Service) proxyFactory.getProxy();
		assertEquals("done", proxy.run());
		assertEquals(1, manager.begins);
		assertEquals(1, manager.commits);
		assertEquals(0, manager.rollbacks);
		assertEquals("plain", proxy.plain());
		assertEquals(1, manager.begins);
	}

	public interface Service {
		String run();
		String plain();
	}

	public static class ServiceImpl implements Service {
		public String run() { return "done"; }
		public String plain() { return "plain"; }
	}

	private static class CountingManager implements PlatformTransactionManager {
		private int begins;
		private int commits;
		private int rollbacks;
		public TransactionStatus getTransaction(org.springframework.transaction.TransactionDefinition definition) { begins++; return new SimpleTransactionStatus(); }
		public void commit(TransactionStatus status) { commits++; }
		public void rollback(TransactionStatus status) { rollbacks++; }
	}
}
