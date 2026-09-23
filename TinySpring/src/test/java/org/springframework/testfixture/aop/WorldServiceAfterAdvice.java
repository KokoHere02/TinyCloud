package org.springframework.testfixture.aop;

import org.springframework.aop.AfterAdvice;

import java.lang.reflect.Method;

/**
 * @author hch
 * @date 2026/9/20
 */
public class WorldServiceAfterAdvice implements AfterAdvice{

	@Override
	public void after(Method method, Object[] args, Object target) throws Throwable {
		System.out.println("WorldServiceAdvice invock method after.....");
	}

}