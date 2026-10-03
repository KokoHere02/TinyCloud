package org.springframework.web.servlet.mvc.method.annotation;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Controller;
import org.springframework.web.HandlerInterceptor;
import org.springframework.web.annotations.RequestMapping;
import org.springframework.web.bind.MethodNotAllowedException;
import org.springframework.web.enums.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;

/**
 * @author hch
 * @date 2026/10/2
 */
public class RequestMappingHandlerMapping
	implements HandlerMapping, ApplicationContextAware, InitializingBean, BeanFactoryAware {

	private ConfigurableListableBeanFactory beanFactory;
	private ConfigurableApplicationContext applicationContext;
	private final Map<String, Map<RequestMethod, HandlerMethod>> handlerMethods =
		new LinkedHashMap<>();
	private List<HandlerInterceptor> interceptors = List.of();

	public void setInterceptors(List<HandlerInterceptor> interceptors) {
		this.interceptors = List.copyOf(interceptors);
	}

	@Override
	public void afterPropertiesSet() throws Exception {
		for (String beanName : beanFactory.getBeanDefinitionsName()) {
			Class<?> beanClass = beanFactory.getBeanDefinition(beanName).getBeanClass();
			if (!beanClass.isAnnotationPresent(Controller.class)) {
				continue;
			}
			RequestMapping classMapping = beanClass.getAnnotation(RequestMapping.class);
			String prefix = classMapping == null ? "" : classMapping.value();
			for (Method method : beanClass.getMethods()) {
				RequestMapping methodMapping =
					method.getAnnotation(RequestMapping.class);

				if (methodMapping == null) {
					continue;
				}
				if (Modifier.isStatic(method.getModifiers())
					|| method.isBridge()
					|| method.isSynthetic()) {
					continue;
				}
				String path = combinePath(prefix, methodMapping.value());
				RequestMethod[] methoded = methodMapping.method();

				registerHandlerMethod(
					path,
					new HandlerMethod(beanName, method),
					methoded
				);
			}
		}
	}

	private String combinePath(String prefix, String value) {
		String left = prefix.replaceAll("^/+|/+$", "");
		String right = value.replaceAll("^/+|/+$", "");

		if (left.isEmpty()) return "/" + right;
		if (right.isEmpty()) return "/" + left;
		return "/" + left + "/" + right;
	}

	private void registerHandlerMethod(
		String path,
		HandlerMethod handlerMethod,
		RequestMethod[] requestMethods
	) {

		RequestMethod[] methods = requestMethods.length == 0
			? RequestMethod.values()
			: requestMethods;
		Map<RequestMethod, HandlerMethod> methodMap =
			handlerMethods.computeIfAbsent(path, key -> new HashMap<>());
		for (RequestMethod requestMethod : methods) {
			HandlerMethod previous =
				methodMap.putIfAbsent(requestMethod, handlerMethod);

			if (previous != null) {
				throw new BeansException(
					"Ambiguous mapping '" + path + "' for " + requestMethod
						+ ": " + previous + " conflicts with " + handlerMethod
				);
			}
		}
	}

	@Override
	public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
		if (!(applicationContext instanceof ConfigurableApplicationContext context)) {
			throw new BeansException(
				"RequestMappingHandlerMapping requires a configurable context"
			);
		}
		this.applicationContext = context;
	}

	@Override
	public HandlerExecutionChain getHandler(HttpServletRequest request) throws Exception {
		String path = request.getRequestURI()
			.substring(request.getContextPath().length());
		String method = request.getMethod();
		;
		Map<RequestMethod, HandlerMethod> methodMap = handlerMethods.get(path);
		if (methodMap == null) {
			return null;
		}
		RequestMethod requestMethod = RequestMethod.converRequestMethod(method);
		HandlerMethod handlerMethod = methodMap.get(requestMethod);
		if (handlerMethod == null) {
			throw new MethodNotAllowedException(
				path,
				methodMap.keySet().toArray(RequestMethod[]::new)
			);
		}
		HandlerExecutionChain chain =
			new HandlerExecutionChain(handlerMethod);
		for (HandlerInterceptor interceptor : interceptors) {
			chain.addInterceptor(interceptor);
		}
		return chain;
	}

	@Override
	public void setBeanFactory(BeanFactory beanFactory) throws BeansException {
		this.beanFactory = (ConfigurableListableBeanFactory) beanFactory;
	}

}