package org.springframework.web.method;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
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
import org.springframework.stereotype.ControllerAdvice;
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
	private List<AdviceEntry> adviceEntries = new ArrayList<>();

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
			} else if (type.isAnnotationPresent(ControllerAdvice.class)) {
				ControllerAdvice controllerAdvice = type.getAnnotation(ControllerAdvice.class);
				ExceptionHandlerMethodResolver resolver = new ExceptionHandlerMethodResolver(type);
				int order = controllerAdvice.order();
				AdviceEntry adviceEntry = new AdviceEntry(beanName, order, resolver);
				addAdviceEntriesByOrder(adviceEntry);
			}
		}
	}

	private void addAdviceEntriesByOrder(AdviceEntry adviceEntry) {
		int index = 0;

		while (index < adviceEntries.size()) {
			AdviceEntry current = adviceEntries.get(index);
			if (adviceEntry.order() < current.order()) {
				break;
			}
			if (adviceEntry.order() == current.order()
				&& adviceEntry.beanName.compareTo(current.beanName) < 0) {
				break;
			}
			index++;
		}

		adviceEntries.add(index, adviceEntry);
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
		ExceptionHandlerMatch match =
			findExceptionHandler(handler, exception);
		if (match == null) {
			return false;
		}
		Object target;
		if (match.local()) {
			target = getController(request, (HandlerMethod) handler);
		} else {
			target = beanFactory.getBean(match.beanName());
		}
		response.resetBuffer();

		Object result = invoker.invoke(
			target,
			match.method(),
			exception,
			request,
			response
		);

		ModelAndView mv = returnValueProcessor.process(
			result,
			match.method,
			match.beanType,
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

	private ExceptionHandlerMatch findExceptionHandler(
		Object handler,
		Exception exception
	) {
		if (handler instanceof HandlerMethod handlerMethod) {
			Class<?> controllerType = beanFactory.getBeanDefinition(
				handlerMethod.getBeanName())
				.getBeanClass();
			ExceptionHandlerMethodResolver resolver = mappings.get(controllerType);
			if (resolver != null) {
				Method method = resolver.resolveMethod(exception);
				if (method != null) {
					return new ExceptionHandlerMatch(
						handlerMethod.getBeanName(),
						controllerType,
						method,
						true
					);
				}
			}
		}
		for (AdviceEntry advice : adviceEntries) {
			Method method =
				advice.methodResolver().resolveMethod(exception);
			if (method == null) {
				continue;
			}

			Class<?> adviceType = beanFactory
				.getBeanDefinition(advice.beanName())
				.getBeanClass();
			return new ExceptionHandlerMatch(
				advice.beanName(),
				adviceType,
				method,
				false
			);
		}
		return null;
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

	private record AdviceEntry(
		String beanName,
		int order,
		ExceptionHandlerMethodResolver methodResolver
	) {
	}

	private record ExceptionHandlerMatch (
		String beanName,
		Class<?> beanType,
		Method method,
		boolean local
	) {
	}

}