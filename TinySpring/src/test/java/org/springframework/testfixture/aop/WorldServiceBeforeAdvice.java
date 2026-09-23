package org.springframework.testfixture.aop;

import org.springframework.aop.BeforeAdvice;

import java.lang.reflect.Method;

/**
 * @author hch
 * @date 2026/9/20
 */
public class WorldServiceBeforeAdvice implements BeforeAdvice{

	@Override
	public void before(Method method, Object[] args, Object target) throws Throwable {
		System.out.println("WorldServiceBeforeAdvice invock method before.....");
	}

}