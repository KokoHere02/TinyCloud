package org.springframework.web.servlet;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Logger;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.HandlerInterceptor;

/**
 * @author hch
 * @date 2026/10/2
 */
public class HandlerExecutionChain {

	private final Object handler;
	private final List<HandlerInterceptor> interceptorList = new ArrayList<>();
	private int interceptorIndex = -1;
	private static final Logger logger = Logger.getLogger(HandlerExecutionChain.class.getName());

	public HandlerExecutionChain(Object handler) {
		this.handler = handler;
	}

	public boolean applyPreHandle(
		HttpServletRequest request,
		HttpServletResponse response,
		Object handler) throws Exception {
		for (int i = 0; i < interceptorList.size(); i++) {
			HandlerInterceptor interceptor = interceptorList.get(i);
			if (!interceptor.preHandle(request, response, this.handler)) {
				triggerAfterCompletion(request, response, null);
				return false;
			}
			interceptorIndex = i;
		}
		return true;
	}

	public void triggerAfterCompletion(
		HttpServletRequest request,
		HttpServletResponse response,
		Exception exception
	) {
		int lastIndex = interceptorIndex;
		interceptorIndex = -1;
		for (int i = lastIndex; i >= 0; i--) {
			try {
				interceptorList.get(i).afterCompletion(request, response, handler, exception);
			} catch (Throwable cleanupError) {
				logger.log(
					java.util.logging.Level.WARNING,
					"Interceptor afterCompletion failed",
					cleanupError
				);
			}
		}
	}

	public void applyPostHandle(
		HttpServletRequest request,
		HttpServletResponse response,
		ModelAndView modelAndView
	) throws Exception{
		for (int i = interceptorList.size() - 1; i >= 0; i--) {
			HandlerInterceptor interceptor = interceptorList.get(i);
			interceptor.postHandle(request, response, handler, modelAndView);
		}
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