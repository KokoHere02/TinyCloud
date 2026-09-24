package org.springframework.testfixture.aop;

import org.springframework.aop.AfterReturningAdvice;

import java.lang.reflect.Method;

/**
 * @author hch
 * @date 2026/9/20
 */
public class WorldServiceAfterReturnAdvice implements AfterReturningAdvice{

	@Override
	public void afterReturning(Object returnValue, Method method, Object[] args, Object target) throws Throwable {
		System.out.println("WorldServiceAdvice invock method afterReturn value.....  " + returnValue);
	}

}