package org.springframework.aop;

import org.junit.Test;

import org.springframework.aop.aspectj.AspectJExpressionPointcut;
import org.springframework.aop.framework.JdkDynamicAopProxy;

/**
 * @author hch
 * @date 2026/9/19
 */
public class DynamicProxyTest {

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

}