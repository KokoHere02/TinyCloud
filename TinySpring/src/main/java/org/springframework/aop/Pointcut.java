package org.springframework.aop;

/**
 * @author hch
 * @date 2026/9/18
 */
public interface Pointcut {

	ClassFilter getClassFilter();

	MethodMatcher getMethodMatcher();
}
