package org.springframework.aop;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;

/**
 * @author hch
 * @date 2026/9/20
 */
public class GenericInterceptor implements MethodInterceptor {

	private BeforeAdvice beforeAdvice;
	private AfterAdvice afterAdvice;
	private AfterReturningAdvice afterReturningAdvice;
	private ThrowsAdvice throwsAdvice;
	private AroundAdvice aroundAdvice;

	@Override
	public Object invoke(MethodInvocation invocation) throws Throwable {
		if (aroundAdvice != null) {
			return aroundAdvice.around(invocation);
		}
		Object result = null;
		try {
			if (beforeAdvice != null) {
				beforeAdvice.before(invocation.getMethod(), invocation.getArguments(), invocation.getThis());
			}
			invocation.proceed();
		} catch (Exception e) {
			if (throwsAdvice != null) {
				throwsAdvice.throwsHandle(e, invocation.getMethod(), invocation.getArguments(), invocation.getThis());
			}
		} finally {
			if (afterAdvice != null) {
				afterAdvice.after(invocation.getMethod(), invocation.getArguments(), invocation.getThis());
			}
		}
		if (afterReturningAdvice != null) {
			afterReturningAdvice.afterReturn(result, invocation.getMethod(), invocation.getArguments(), invocation.getThis());
		}

		return result;
	}

	public void setBeforeAdvice(BeforeAdvice beforeAdvice) {
		this.beforeAdvice = beforeAdvice;
	}

	public void setAfterAdvice(AfterAdvice afterAdvice) {
		this.afterAdvice = afterAdvice;
	}

	public void setAfterReturningAdvice(AfterReturningAdvice afterReturningAdvice) {
		this.afterReturningAdvice = afterReturningAdvice;
	}

	public void setThrowsAdvice(ThrowsAdvice throwsAdvice) {
		this.throwsAdvice = throwsAdvice;
	}

	public void setAroundAdvice(AroundAdvice aroundAdvice) {
		this.aroundAdvice = aroundAdvice;
	}

}