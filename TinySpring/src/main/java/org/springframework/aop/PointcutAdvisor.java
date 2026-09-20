package org.springframework.aop;

/**
 * @author hch
 * @date 2026/9/20
 */
public interface PointcutAdvisor extends Advisor {

	Pointcut getPointcut();
}