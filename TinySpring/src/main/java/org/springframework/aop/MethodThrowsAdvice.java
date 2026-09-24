package org.springframework.aop;

import java.lang.reflect.Method;

/**
 * @author hch
 * @date 2026/9/24
 */
public interface MethodThrowsAdvice extends ThrowsAdvice {

	void throwsHandle(Throwable throwable, Method method, Object[] agrs, Object target);

}
