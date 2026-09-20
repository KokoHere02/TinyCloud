package org.springframework.aop;

import java.lang.reflect.Method;

import org.aopalliance.aop.Advice;

/**
 * @author hch
 * @date 2026/9/20
 */
public interface AfterAdvice extends Advice {

	void after(Method method, Object[] args, Object target) throws Throwable;
}
