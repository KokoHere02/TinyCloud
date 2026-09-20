package org.springframework.aop;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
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
		MethodMatcher methodMatcher = new AspectJExpressionPointcut("execution(* org.springframework.aop.WorldService.explode(..))").getMethodMatcher();

		advisedSupport.setMethodInterceptor(methodInterceptor);
		advisedSupport.setMethodMatcher(methodMatcher);
		advisedSupport.setTargetSource(targetSource);
		WorldService proxy = (WorldService) new JdkDynamicAopProxy(advisedSupport).getProxy();
		proxy.explode();
	}

	@Before
	public void setup() {
		advisedSupport = new AdvisedSupport();
		WorldService worldService = new WorldServiceImpl();

		TargetSource targetSource = new TargetSource(worldService);
		WorldServiceInterceptor serviceInterceptor = new WorldServiceInterceptor();
		MethodMatcher methodMatcher = new AspectJExpressionPointcut("execution(* org.springframework.aop.WorldService.explode(..))").getMethodMatcher();
		advisedSupport.setMethodMatcher(methodMatcher);
		advisedSupport.setTargetSource(targetSource);
		advisedSupport.setMethodInterceptor(serviceInterceptor);

	}

	@Test
	public void testCglibDynamicProxy() {
		WorldService proxy = (WorldService) new CglibAopProxy(advisedSupport).getProxy();
		proxy.explode();
	}

	@Test
	public void testProxyFactory() {
		advisedSupport.setProxyTargetClass(false);
		ProxyFactory proxyFactory = new ProxyFactory(advisedSupport);
		WorldService proxy = (WorldService) proxyFactory.getProxy();
		proxy.explode();

		advisedSupport.setProxyTargetClass(true);
		ProxyFactory factory = new ProxyFactory(advisedSupport);
		WorldService proxy2 = (WorldService)factory.getProxy();
		proxy2.explode();
	}

	@Test
	public void testBeforeAdvice() {
		WorldServiceBeforeAdvice beforeAdvice = new WorldServiceBeforeAdvice();

		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setBeforeAdvice(beforeAdvice);
		advisedSupport.setMethodInterceptor(interceptor);
		ProxyFactory factory = new ProxyFactory(advisedSupport);
		WorldService worldService = (WorldService) factory.getProxy();
		worldService.explode();
	}

	@Test
	public void testAfterAdvice() {
		WorldServiceAfterAdvice beforeAdvice = new WorldServiceAfterAdvice();

		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setAfterAdvice(beforeAdvice);
		advisedSupport.setMethodInterceptor(interceptor);
		ProxyFactory factory = new ProxyFactory(advisedSupport);
		WorldService worldService = (WorldService) factory.getProxy();
		worldService.explode();
	}

	@Test
	public void testAfterReturnAdvice() {
		WorldServiceAfterReturnAdvice afterReturnAdvice = new WorldServiceAfterReturnAdvice();

		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setAfterReturningAdvice(afterReturnAdvice);
		advisedSupport.setMethodInterceptor(interceptor);
		ProxyFactory factory = new ProxyFactory(advisedSupport);
		WorldService worldService = (WorldService) factory.getProxy();
		worldService.explode();
	}

	@Test
	public void testAroundAdvice() {
		WorldServiceAroundAdvice aroundAdvice = new WorldServiceAroundAdvice();

		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setAroundAdvice(aroundAdvice);
		advisedSupport.setMethodInterceptor(interceptor);
		ProxyFactory factory = new ProxyFactory(advisedSupport);
		WorldService worldService = (WorldService) factory.getProxy();
		worldService.explode();
	}

	@Test
	public void testAdvisor() throws Exception {
		WorldService worldService = new WorldServiceImpl();

		String expression = "execution(* org.springframework.aop.WorldService.explode(..))";
		AspectJExpressionPointcutAdvisor advisor = new AspectJExpressionPointcutAdvisor();
		advisor.setExpression(expression);
		WorldServiceBeforeAdvice beforeAdvice = new WorldServiceBeforeAdvice();
		GenericInterceptor interceptor = new GenericInterceptor();
		interceptor.setBeforeAdvice(beforeAdvice);
		advisor.setAdvice(interceptor);
		ClassFilter classFilter = advisor.getPointcut().getClassFilter();
		if (classFilter.matches(worldService.getClass())) {
			TargetSource targetSource = new TargetSource(worldService);
			advisedSupport.setTargetSource(targetSource);
			advisedSupport.setMethodInterceptor((MethodInterceptor) advisor.getAdvice());
			advisedSupport.setMethodMatcher(advisor.getPointcut().getMethodMatcher());
			WorldService proxy = (WorldService) new ProxyFactory(advisedSupport).getProxy();
			proxy.explode();
		}
	}
}