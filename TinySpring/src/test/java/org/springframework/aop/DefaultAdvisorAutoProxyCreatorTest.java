package org.springframework.aop;

import org.springframework.testfixture.aop.WorldService;
import org.springframework.testfixture.aop.WorldServiceInterceptor;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import org.springframework.aop.aspectj.AspectJExpressionPointcutAdvisor;
import org.springframework.context.support.ClassPathXmlApplicationContext;

import static org.junit.Assert.*;

public class DefaultAdvisorAutoProxyCreatorTest {

	private ClassPathXmlApplicationContext applicationContext;

	@Before
	public void setUp() {
		applicationContext = new ClassPathXmlApplicationContext("classpath:aop/auto-proxy.xml");
	}

	@After
	public void tearDown() {
		if (applicationContext != null) {
			applicationContext.close();
		}
	}

	@Test
	public void testMatchingBeanIsAutomaticallyProxied() {
		WorldService worldService = applicationContext.getBean("worldService", WorldService.class);

		assertTrue("Matching bean should be a JDK proxy", Proxy.isProxyClass(worldService.getClass()));
		assertSame("Singleton lookups should return the same proxy",
			worldService, applicationContext.getBean("worldService"));
	}

	@Test
	public void testAdviceRunsBeforeAndAfterTargetMethod() {
		WorldService worldService = applicationContext.getBean("worldService", WorldService.class);
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		PrintStream originalOut = System.out;

		// The existing service and interceptor expose their behavior through console output.
		try (PrintStream capturedOut = new PrintStream(output, true, StandardCharsets.UTF_8)) {
			System.setOut(capturedOut);
			worldService.explode();
		} finally {
			System.setOut(originalOut);
		}

		String newline = System.lineSeparator();
		assertEquals("Do something before the earth explodes" + newline
			+ "The Earth is going to explode" + newline
			+ "Do something after the earth explodes" + newline,
			output.toString(StandardCharsets.UTF_8));
	}

	@Test
	public void testNonMatchingBeanIsNotProxied() {
		DefaultAdvisorAutoProxyCreator creator = applicationContext.getBean(
			"autoProxyCreator", DefaultAdvisorAutoProxyCreator.class);
		Object bean = new Object();

		assertSame(bean, creator.postProcessAfterInitialization(bean, "unmatchedBean"));
	}

	@Test
	public void testInfrastructureObjectsAreNotProxied() {
		DefaultAdvisorAutoProxyCreator creator = applicationContext.getBean(
			"autoProxyCreator", DefaultAdvisorAutoProxyCreator.class);
		AspectJExpressionPointcutAdvisor advisor = applicationContext.getBean(
			"pointcutAdvisor", AspectJExpressionPointcutAdvisor.class);
		Object advice = applicationContext.getBean("methodInterceptor");
		Pointcut pointcut = advisor.getPointcut();

		assertEquals(AspectJExpressionPointcutAdvisor.class, advisor.getClass());
		assertEquals(WorldServiceInterceptor.class, advice.getClass());
		assertSame(advice, advisor.getAdvice());
		assertSame(advisor, creator.postProcessAfterInitialization(advisor, "pointcutAdvisor"));
		assertSame(advice, creator.postProcessAfterInitialization(advice, "methodInterceptor"));
		assertSame(pointcut, creator.postProcessAfterInitialization(pointcut, "pointcut"));
	}
}
