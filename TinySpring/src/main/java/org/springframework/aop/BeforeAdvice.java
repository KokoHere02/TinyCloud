package org.springframework.aop;

import java.lang.reflect.Method;

import org.aopalliance.aop.Advice;

/**
 * @author hch
 * @date 2026/9/20
 */
public interface BeforeAdvice extends Advice {

	void before(Method method, Object[] args, Object target) throws Throwable;
}