package org.springframework.testfixture.aop;

import org.springframework.aop.AroundAdvice;

import org.aopalliance.intercept.MethodInvocation;

/**
 * @author hch
 * @date 2026/9/20
 */
public class WorldServiceAroundAdvice implements AroundAdvice{

	@Override
	public Object around(MethodInvocation methodInvocation) throws Throwable {
		System.out.println("[before]WorldServiceAdvice invock method AroundAdvice.....  ");
		methodInvocation.proceed();
		System.out.println("[after]WorldServiceAdvice invock method AroundAdvice.....  ");
		return null;
	}

}