package org.springframework.aop;

import java.lang.reflect.Method;

/**
 * @author hch
 * @date 2026/9/18
 */
public interface MethodMatcher {

	boolean matcher(Class<?> clazz, Method method);
}
