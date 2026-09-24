package org.springframework.aop;

import java.lang.reflect.Method;

/**
 * @author hch
 * @date 2026/9/24
 */
public interface MethodBeforeAdvice extends BeforeAdvice {

	void before(Method method, Object[] args, Object target) throws Throwable;

}
