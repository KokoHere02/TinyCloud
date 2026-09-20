package org.springframework.aop;

import java.lang.reflect.Method;

import org.aopalliance.aop.Advice;

/**
 * @author hch
 * @date 2026/9/20
 */
public interface ThrowsAdvice extends Advice {

	void throwsHandle(Throwable throwable, Method method, Object[] agrs, Object target);
}
