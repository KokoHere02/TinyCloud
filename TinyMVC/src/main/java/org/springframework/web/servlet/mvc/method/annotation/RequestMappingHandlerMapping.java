package org.springframework.web.servlet.mvc.method.annotation;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
import org.springframework.web.annotations.PathVariable;
import org.springframework.web.annotations.RequestBody;
import org.springframework.web.annotations.RequestMapping;
import org.springframework.web.annotations.RequestParam;
import org.springframework.web.bind.InvalidPathVariableEncodingException;
import org.springframework.web.bind.MethodNotAllowedException;
import org.springframework.web.enums.RequestMethod;
import org.springframework.web.matcher.PathPattern;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.method.RequestParamConverter;
import org.springframework.web.method.ResponseStatusResolver;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.PathVariableDecoder;

/**
 * @author hch
 * @date 2026/10/2
 */
public class RequestMappingHandlerMapping
	implements HandlerMapping, ApplicationContextAware, InitializingBean, BeanFactoryAware {

	private ConfigurableListableBeanFactory beanFactory;
	private ConfigurableApplicationContext applicationContext;
	private final ResponseStatusResolver responseStatusResolver = new ResponseStatusResolver();
	private final Map<String, Map<RequestMethod, HandlerMethod>> handlerMethods =
		new LinkedHashMap<>();
	private List<HandlerInterceptor> interceptors = List.of();

	private final Map<String, PathPattern> pathPatterns =
		new LinkedHashMap<>();

	private final RequestParamConverter converter =
		new RequestParamConverter();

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
				responseStatusResolver.validate(method, beanClass);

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
		PathPattern pattern = new PathPattern(path);

		validatePathVariables(pattern, handlerMethod.getMethod());

		RequestMethod[] methods = requestMethods.length == 0
			? RequestMethod.values()
			: requestMethods;
		for (Map.Entry<String, PathPattern> entry : pathPatterns.entrySet()) {
			if (!entry.getValue().getStructure()
				.equals(pattern.getStructure())) {
				continue;
			}

			Map<RequestMethod, HandlerMethod> registered =
				handlerMethods.get(entry.getKey());

			for (RequestMethod method : methods) {
				HandlerMethod previous = registered.get(method);

				if (previous != null) {
					throw new BeansException(
						"Ambiguous mapping '" + path + "' for " + method
							+ ": " + previous
							+ " conflicts with " + handlerMethod
					);
				}
			}

		}

		Map<RequestMethod, HandlerMethod> methodMap =
			handlerMethods.computeIfAbsent(path, key -> new HashMap<>());
		for (RequestMethod method : methods) {
			methodMap.put(method, handlerMethod);
		}
		pathPatterns.putIfAbsent(path, pattern);
	}

	private void validatePathVariables(PathPattern pattern, Method method) {
		for (Parameter parameter : method.getParameters()) {
			PathVariable annotation =
				parameter.getAnnotation(PathVariable.class);
			if (annotation == null) {
				continue;
			}
			String name = annotation.value();
			if (name.isBlank() || !pattern.hasVariable(name)) {
				throw new BeansException(
					"Invalid @PathVariable '" + name
						+ "' in " + method.toGenericString()
				);
			}

			if (!converter.supports(parameter.getType())) {
				throw new BeansException(
					"Unsupported @PathVariable type: "
						+ parameter.getType().getName()
						+ " in " + method.toGenericString()
				);
			}
			if (parameter.isAnnotationPresent(RequestParam.class)
				|| parameter.isAnnotationPresent(RequestBody.class)) {
				throw new BeansException(
					"Conflicting parameter annotations: " + parameter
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
		request.removeAttribute(
			HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);

		String path = request.getRequestURI()
			.substring(request.getContextPath().length());

		String method = request.getMethod();
		RequestMethod requestMethod = RequestMethod.converRequestMethod(method);

		Set<RequestMethod> allowedMethods =
			EnumSet.noneOf(RequestMethod.class);

		List<Match> directMatches = new ArrayList<>();
		List<Match> headFallbackMatches = new ArrayList<>();

		for (Map.Entry<String, PathPattern> entry : pathPatterns.entrySet()) {
			PathPattern pattern = entry.getValue();
			Map<String, String> variables =
				pattern.matchAndExtract(path);

			if (variables == null) {
				continue;
			}

			Map<RequestMethod, HandlerMethod> methodMap =
				handlerMethods.get(entry.getKey());
			allowedMethods.addAll(methodMap.keySet());
			HandlerMethod direct = methodMap.get(requestMethod);

			if (direct != null) {
				directMatches.add(new Match(
					direct,
					variables,
					pattern.getLiteralCount()
				));
			}
			if (requestMethod == RequestMethod.HEAD) {
				HandlerMethod getHandler =
					methodMap.get(RequestMethod.GET);
				if (getHandler != null) {
					headFallbackMatches.add(new Match(
						getHandler,
						variables,
						pattern.getLiteralCount()
					));
				}
			}
		}
		List<Match> candidates = directMatches;
		if (requestMethod == RequestMethod.HEAD
			&& candidates.isEmpty()) {
			candidates = headFallbackMatches;
		}

		if (candidates.isEmpty()) {
			if (allowedMethods.isEmpty()) {
				// 没有任何路径匹配，由 DispatcherServlet 返回 404
				return null;
			}
			throw new MethodNotAllowedException(
				path,
				allowedMethods.toArray(RequestMethod[]::new)
			);
		}
		int highestScore = candidates.stream()
			.mapToInt(Match::literalCount)
			.max()
			.orElseThrow();

		List<Match> bestMatches = candidates.stream()
			.filter(match -> match.literalCount() == highestScore)
			.toList();

		if (bestMatches.size() != 1) {
			throw new IllegalStateException(
				"Ambiguous handler methods for path: " + path
			);
		}
		Match selected = bestMatches.get(0);

		Map<String, String> variables = new LinkedHashMap<>();
		for (Map.Entry<String, String> entry
			: selected.variables().entrySet()) {

			String decoded;
			try {
				decoded = PathVariableDecoder.decode(entry.getValue());
			} catch (IllegalArgumentException ex) {
				// 新增一个专门表示路径变量编码错误的异常。
				throw new InvalidPathVariableEncodingException(
					entry.getKey(), ex);
			}

			variables.put(entry.getKey(), decoded);
		}
		// 只有最终选中的映射才写入变量
		request.setAttribute(
			HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE,
			variables
		);
		HandlerExecutionChain chain =
			new HandlerExecutionChain(selected.handler());
		for (HandlerInterceptor interceptor : interceptors) {
			chain.addInterceptor(interceptor);
		}
		return chain;

	}

	@Override
	public void setBeanFactory(BeanFactory beanFactory) throws BeansException {
		this.beanFactory = (ConfigurableListableBeanFactory) beanFactory;
	}

	private record Match(
		HandlerMethod handler,
		Map<String, String> variables,
		int literalCount
	) {
	}

}