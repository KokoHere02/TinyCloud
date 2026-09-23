package org.springframework.aop;

import org.springframework.testfixture.aop.HelloService;

import java.lang.reflect.Method;

import org.junit.Assert;
import org.junit.Test;

import org.springframework.aop.aspectj.AspectJExpressionPointcut;

public class PointcutExpressionTest {

	@Test
	public void testPointcutExpression() throws Exception {
		AspectJExpressionPointcut pointcut = new AspectJExpressionPointcut("execution(* org.springframework.testfixture.aop.HelloService.*(..))");
		Class<HelloService> clazz = HelloService.class;
		Method method = clazz.getDeclaredMethod("sayHello");

		Assert.assertTrue(pointcut.matches(clazz));
		Assert.assertTrue(pointcut.matcher(clazz, method));
	}
}