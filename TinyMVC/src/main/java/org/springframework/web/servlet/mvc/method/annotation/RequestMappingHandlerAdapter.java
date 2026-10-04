package org.springframework.web.servlet.mvc.method.annotation;

import java.lang.reflect.Method;
import java.util.List;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.ConfigurableListableBeanFactory;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.method.HandlerMethodReturnValueHandler;
import org.springframework.web.method.InvocableHandlerMethod;
import org.springframework.web.method.ModelAndViewReturnValueHandler;
import org.springframework.web.method.PathVariableMethodArgumentResolver;
import org.springframework.web.method.RequestParamMethodArgumentResolver;
import org.springframework.web.method.RequestResponseBodyMethodProcessor;
import org.springframework.web.servlet.HandlerAdapter;
import org.springframework.web.servlet.ModelAndView;

/**
 * @author hch
 * @date 2026/10/3
 */
public class RequestMappingHandlerAdapter implements HandlerAdapter, BeanFactoryAware {

	private ConfigurableListableBeanFactory beanFactory;

	private final InvocableHandlerMethod invocableHandlerMethod =
		new InvocableHandlerMethod(
			List.of(
				new RequestParamMethodArgumentResolver(),
				new RequestResponseBodyMethodProcessor(),
				new PathVariableMethodArgumentResolver()
			)
		);

	private final List<HandlerMethodReturnValueHandler> returnValueHandlers =
		List.of(
			new RequestResponseBodyMethodProcessor(),
			new ModelAndViewReturnValueHandler()
		);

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
		Object result = invocableHandlerMethod.invoke(handlerMethod, beanFactory, request, response);

		Class<?> controllerType = beanFactory
			.getBeanDefinition(handlerMethod.getBeanName())
			.getBeanClass();


		for (HandlerMethodReturnValueHandler returnValueHandler : returnValueHandlers) {
			if (returnValueHandler.supportsReturnType(method, controllerType)) {
				return returnValueHandler.handleReturnValue(
					result, method, controllerType, request, response
				);
			}
		}

		throw new ServletException(
			"Unsupported controller return type: "
				+ result.getClass().getName()
				+ ", method: " + method.toGenericString()
		);

	}



}
