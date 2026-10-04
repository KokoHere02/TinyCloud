package org.springframework.web.method;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.ViewRenderer.ViewRenderer;
import org.springframework.web.servlet.view.ViewResolver;

/**
 * @author hch
 * @date 2026/10/4
 */
public class ExceptionHandlerExceptionResolver
	implements HandlerExceptionResolver,
	BeanFactoryAware,
	ApplicationContextAware,
	InitializingBean {

	private ConfigurableListableBeanFactory beanFactory;
	private ApplicationContext applicationContext;

	private final Map<Class<?>, ExceptionHandlerMethodResolver> mappings =
		new HashMap<>();

	private final ExceptionHandlerMethodInvoker invoker =
		new ExceptionHandlerMethodInvoker();

	private final HandlerMethodReturnValueProcessor returnValueProcessor =
		new HandlerMethodReturnValueProcessor();

	@Override
	public void setBeanFactory(BeanFactory beanFactory)
		throws BeansException {
		this.beanFactory =
			(ConfigurableListableBeanFactory) beanFactory;
	}

	@Override
	public void afterPropertiesSet() throws Exception {
		for (String beanName : beanFactory.getBeanDefinitionsName()) {
			Class<?> type = beanFactory
				.getBeanDefinition(beanName)
				.getBeanClass();

			if (type.isAnnotationPresent(org.springframework.stereotype.Controller.class)) {
				mappings.computeIfAbsent(
					type,
					ExceptionHandlerMethodResolver::new
				);
			}
		}
	}

	@Override
	public void setApplicationContext(ApplicationContext applicationContext)
		throws BeansException {
		this.applicationContext = applicationContext;
	}

	@Override
	public boolean resolveException(
		HttpServletRequest request,
		HttpServletResponse response,
		Object handler,
		Exception exception
	) throws Exception {
		if (response.isCommitted()) {
			return false;
		}
		if (!(handler instanceof HandlerMethod handlerMethod)) {
			return false;
		}
		Class<?> controllerType = beanFactory
			.getBeanDefinition(handlerMethod.getBeanName())
			.getBeanClass();
		ExceptionHandlerMethodResolver resolver =
			mappings.get(controllerType);
		if (resolver == null) {
			return false;
		}
		Method exceptionMethod = resolver.resolveMethod(exception);
		if (exceptionMethod == null) {
			return false;
		}
		Object controller = getController(request, handlerMethod);
		response.resetBuffer();
		Object result = invoker.invoke(
			controller,
			exceptionMethod,
			exception,
			request,
			response
		);

		ModelAndView mv = returnValueProcessor.process(
			result,
			exceptionMethod,
			controllerType,
			request,
			response
		);
		if (mv != null) {
			List<ViewResolver> viewResolvers = List.copyOf(
				applicationContext
					.getBeansOfType(ViewResolver.class)
					.values()
			);
			ViewRenderer.render(
				mv, viewResolvers, request, response
			);
		}
		return true;
	}

	private Object getController(
		HttpServletRequest request,
		HandlerMethod handlerMethod
	) {
		Object attribute = request.getAttribute(
			InvocableHandlerMethod.CONTROLLER_ATTRIBUTE
		);
		if (attribute
			instanceof InvocableHandlerMethod.ControllerInvocation invocation
			&& invocation.handler() == handlerMethod) {
			return invocation.controller();
		}
		return beanFactory.getBean(handlerMethod.getBeanName());
	}

}