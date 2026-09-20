package org.springframework.aop;

import org.aopalliance.aop.Advice;
import org.aopalliance.intercept.MethodInvocation;

/**
 * @author hch
 * @date 2026/9/20
 */
public interface AroundAdvice extends Advice {

	Object around(MethodInvocation methodInvocation) throws Throwable;
}
