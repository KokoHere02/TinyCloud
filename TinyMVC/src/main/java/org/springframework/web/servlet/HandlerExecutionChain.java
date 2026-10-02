package org.springframework.web.servlet;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.web.HandlerInterceptor;

/**
 * @author hch
 * @date 2026/10/2
 */
public class HandlerExecutionChain {

	private final Object handler;
	private final List<HandlerInterceptor> interceptorList = new ArrayList<>();


	public HandlerExecutionChain(Object handler) {
		this.handler = handler;
	}

	public Object getHandler() {
		return handler;
	}

	public void addInterceptor(HandlerInterceptor interceptor) {
		this.interceptorList.add(interceptor);
	}

	public void addInterceptor(int index, HandlerInterceptor interceptor) {
		this.interceptorList.add(index, interceptor);
	}

	public HandlerInterceptor[] getInterceptors() {
		return (!this.interceptorList.isEmpty() ? this.interceptorList.toArray(new HandlerInterceptor[0]) : null);
	}

	public List<HandlerInterceptor> getInterceptorList() {
		return (!this.interceptorList.isEmpty() ? Collections.unmodifiableList(this.interceptorList) :
			Collections.emptyList());
	}
}