package org.springframework.web.servlet.mvc.method.annotation;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.ConfigurableListableBeanFactory;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerAdapter;
import org.springframework.web.servlet.ModelAndView;

/**
 * @author hch
 * @date 2026/10/3
 */
public class RequestMappingHandlerAdapter implements HandlerAdapter, BeanFactoryAware {

	private ConfigurableListableBeanFactory beanFactory;


	@Override
	public void setBeanFactory(BeanFactory beanFactory) throws BeansException {
		this.beanFactory = (ConfigurableListableBeanFactory)beanFactory;
	}

	@Override
	public boolean supports(Object handler) {
		return handler instanceof HandlerMethod;
	}

	@Override
	public ModelAndView handle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		if (!(handler instanceof HandlerMethod handlerMethod)) {
			throw new ServletException(
				"Unsupported handler: " + handler
			);
		}
		Method method = handlerMethod.getMethod();

		if (method.getParameterCount() != 0) {
			throw new ServletException(
				"Only no-argument controller methods are supported: "
					+ method.toGenericString()
			);
		}
		Object controller = beanFactory.getBean(handlerMethod.getBeanName());
		Object result = invokeMethod(method, controller);

		return toModelAndView(result, method);
	}

	private Object invokeMethod(
		Method method,
		Object controller
	) throws Exception {
		try {
			return method.invoke(controller);
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause();

			if (cause instanceof Exception exception) {
				throw exception;
			}

			if (cause instanceof Error error) {
				throw error;
			}
			throw new ServletException(
				"Controller invocation failed: "
					+ method.toGenericString(),
				cause
			);
		}
	}

	private ModelAndView toModelAndView(Object result, Method method) throws ServletException {
		if (result == null) {
			return null;
		}
		if (result instanceof ModelAndView modelAndView) {
			return modelAndView;
		}
		if (result instanceof String viewName) {
			return new ModelAndView(viewName);
		}
		throw new ServletException(
			"Unsupported controller return type: "
				+ result.getClass().getName()
				+ ", method: " + method.toGenericString()
		);

	}

}