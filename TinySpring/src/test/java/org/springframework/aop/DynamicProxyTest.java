package org.springframework.aop;

import org.springframework.testfixture.aop.WorldService;
import org.springframework.testfixture.aop.WorldServiceImpl;
import org.springframework.testfixture.aop.WorldServiceInterceptor;
import org.springframework.testfixture.aop.WorldServiceBeforeAdvice;
import org.springframework.testfixture.aop.WorldServiceAfterAdvice;
import org.springframework.testfixture.aop.WorldServiceAfterReturnAdvice;
import org.springframework.testfixture.aop.WorldServiceAroundAdvice;

import org.aopalliance.intercept.MethodInterceptor;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.lang.reflect.Proxy;
import static org.junit.Assert.*;
import org.junit.Before;
import org.junit.Test;

import org.springframework.aop.aspectj.AspectJExpressionPointcut;
import org.springframework.aop.aspectj.AspectJExpressionPointcutAdvisor;
import org.springframework.aop.framework.CglibAopProxy;
import org.springframework.aop.framework.JdkDynamicAopProxy;
import org.springframework.aop.framework.ProxyFactory;

/**
 * @author hch
 * @date 2026/9/19
 */
public class DynamicProxyTest {

	private AdvisedSupport advisedSupport;

	@Test
	public void testJdkDynamicProxy() {
		WorldService service = new WorldServiceImpl();

		AdvisedSupport advisedSupport = new AdvisedSupport();
		WorldServiceInterceptor methodInterceptor = new WorldServiceInterceptor();
		TargetSource targetSource = new TargetSource(service);
		MethodMatcher methodMatcher = new AspectJExpressionPointcut("execution(* org.springframework.testfixture.aop.WorldService.explode(..))").getMethodMatcher();

		advisedSupport.setMethodInterceptor(methodInterceptor);
		advisedSupport.setMethodMatcher(methodMatcher);
		advisedSupport.setTargetSource(targetSource);
		WorldService proxy = (WorldService) new JdkDynamicAopProxy(advisedSupport).getProxy();
		assertOutput(proxy, "Do something before the earth explodes", "The Earth is going to explode", "Do something after the earth explodes");
	}

	@Before
	public void setup() {
		advisedSupport = new AdvisedSupport();
		WorldService worldService = new WorldServiceImpl();

		TargetSource targetSource = new TargetSource(worldService);
		WorldServiceInterceptor serviceInterceptor = new WorldServiceInterceptor();
		MethodMatcher methodMatcher = new AspectJExpressionPointcut("execution(* org.springframework.testfixture.aop.WorldService.explode(..))").getMethodMatcher();
		advisedSupport.setMethodMatcher(methodMatcher);
		advisedSupport.setTargetSource(targetSource);
		advisedSupport.setMethodInterceptor(serviceInterceptor);

	}

	@Test
	public void testCglibDynamicProxy() {
		WorldService proxy = (WorldService) new CglibAopProxy(advisedSupport).getProxy();
		assertOutput(proxy, "Do something before the earth explodes", "The Earth is going to explode", "Do something after the earth explodes");
	}

	@Test
	public void testProxyFactory() {
		advisedSupport.setProxyTargetClass(false);
		ProxyFactory proxyFactory = configuredFactory();
		WorldService proxy = (WorldService) proxyFactory.getProxy();
		assertOutput(proxy, "Do something before the earth explodes", "The Earth is going to explode", "Do something after the earth explodes");

		advisedSupport.setProxyTargetClass(true);
		ProxyFactory factory = configuredFactory();
		WorldService proxy2 = (WorldService)factory.getProxy();
		assertTrue(Proxy.isProxyClass(proxy.getClass()));
		assertTrue(proxy2 instanceof WorldServiceImpl);
		assertNotEquals(WorldServiceImpl.class, proxy2.getClass());
		assertOutput(proxy2, "Do something before the earth explodes", "The Earth is going to explode", "Do something after the earth explodes");
	}

	@Test
	public void testBeforeAdvice() {
		WorldServiceBeforeAdvice beforeAdvice = new WorldServiceBeforeAdvice();

		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setBeforeAdvice(beforeAdvice);
		advisedSupport.setMethodInterceptor(interceptor);
		ProxyFactory factory = configuredFactory();
		WorldService worldService = (WorldService) factory.getProxy();
		assertOutput(worldService, "WorldServiceBeforeAdvice invock method before.....", "The Earth is going to explode");
	}

	@Test
	public void testAfterAdvice() {
		WorldServiceAfterAdvice beforeAdvice = new WorldServiceAfterAdvice();

		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setAfterAdvice(beforeAdvice);
		advisedSupport.setMethodInterceptor(interceptor);
		ProxyFactory factory = configuredFactory();
		WorldService worldService = (WorldService) factory.getProxy();
		assertOutput(worldService, "The Earth is going to explode", "WorldServiceAdvice invock method after.....");
	}

	@Test
	public void testAfterReturnAdvice() {
		WorldServiceAfterReturnAdvice afterReturnAdvice = new WorldServiceAfterReturnAdvice();

		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setAfterReturningAdvice(afterReturnAdvice);
		advisedSupport.setMethodInterceptor(interceptor);
		ProxyFactory factory = configuredFactory();
		WorldService worldService = (WorldService) factory.getProxy();
		assertOutput(worldService, "The Earth is going to explode", "WorldServiceAdvice invock method afterReturn value.....  null");
	}

	@Test
	public void testAroundAdvice() {
		WorldServiceAroundAdvice aroundAdvice = new WorldServiceAroundAdvice();

		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setAroundAdvice(aroundAdvice);
		advisedSupport.setMethodInterceptor(interceptor);
		ProxyFactory factory = configuredFactory();
		WorldService worldService = (WorldService) factory.getProxy();
		assertOutput(worldService, "[before]WorldServiceAdvice invock method AroundAdvice.....  ", "The Earth is going to explode", "[after]WorldServiceAdvice invock method AroundAdvice.....  ");
	}

	@Test
	public void testAdvisor() throws Exception {
		WorldService worldService = new WorldServiceImpl();

		String expression = "execution(* org.springframework.testfixture.aop.WorldService.explode(..))";
		AspectJExpressionPointcutAdvisor advisor = new AspectJExpressionPointcutAdvisor();
		advisor.setExpression(expression);
		WorldServiceBeforeAdvice beforeAdvice = new WorldServiceBeforeAdvice();
		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setBeforeAdvice(beforeAdvice);
		advisor.setAdvice(interceptor);
		ClassFilter classFilter = advisor.getPointcut().getClassFilter();
		assertTrue(classFilter.matches(worldService.getClass()));
		{
			TargetSource targetSource = new TargetSource(worldService);
			advisedSupport.setTargetSource(targetSource);
			advisedSupport.setMethodInterceptor((MethodInterceptor) advisor.getAdvice());
			advisedSupport.setMethodMatcher(advisor.getPointcut().getMethodMatcher());
			WorldService proxy = (WorldService) configuredFactory().getProxy();
			assertOutput(proxy, "WorldServiceBeforeAdvice invock method before.....", "The Earth is going to explode");
		}
	}
    private ProxyFactory configuredFactory() {
        ProxyFactory factory = new ProxyFactory();
        factory.setTargetSource(advisedSupport.getTargetSource());
        factory.setMethodMatcher(advisedSupport.getMethodMatcher());
        factory.setMethodInterceptor(advisedSupport.getMethodInterceptor());
        factory.setProxyTargetClass(advisedSupport.isProxyTargetClass());
        return factory;
    }

    private void assertOutput(WorldService service, String... lines) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        PrintStream original = System.out;
        try (PrintStream captured = new PrintStream(output, true, StandardCharsets.UTF_8)) {
            System.setOut(captured);
            service.explode();
        } finally {
            System.setOut(original);
        }
        assertEquals(String.join(System.lineSeparator(), lines) + System.lineSeparator(),
                output.toString(StandardCharsets.UTF_8));
    }
}
