package org.springframework.aop.aspectj;

import org.aopalliance.aop.Advice;

import org.springframework.aop.PointcutAdvisor;
import org.springframework.aop.Pointcut;

/**
 * @author hch
 * @date 2026/9/20
 */
public class AspectJExpressionPointcutAdvisor implements PointcutAdvisor {

	private String expression;

	private Advice advice;

	private AspectJExpressionPointcut pointcut;

	public void setExpression(String expression) {
		this.expression = expression;
	}

	public void setAdvice(Advice advice) {
		this.advice = advice;
	}

	@Override
	public Pointcut getPointcut() {
		if (pointcut == null) {
			pointcut = new AspectJExpressionPointcut(expression);
		}
		return pointcut;
	}

	@Override
	public Object getAdvice() {
		return advice;
	}

}