package org.springframework.web.method;

import java.lang.reflect.Method;

/**
 * @author hch
 * @date 2026/10/2
 */
public class HandlerMethod {

	private final String beanName;
	private final Method method;

	public HandlerMethod(String beanName, Method method) {
		this.beanName = beanName;
		this.method = method;
	}

	public String getBeanName() {
		return beanName;
	}

	public Method getMethod() {
		return method;
	}

	@Override
	public String toString() {
		return beanName + " -> " + method.toGenericString();
	}

}