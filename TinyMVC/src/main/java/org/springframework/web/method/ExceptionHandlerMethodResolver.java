package org.springframework.web.method;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.BeansException;
import org.springframework.web.annotations.ExceptionHandler;

/**
 * @author hch
 * @date 2026/10/4
 */
public class ExceptionHandlerMethodResolver {

	private final Map<Class<? extends Exception>, Method> mappings =
		new HashMap<>();
	private final ResponseStatusResolver responseStatusResolver = new ResponseStatusResolver();

	public ExceptionHandlerMethodResolver(Class<?> controllerType) {
		validateVisibility(controllerType);

		for (Method method : controllerType.getMethods()) {
			if (method.isBridge() || method.isSynthetic()) {
				continue;
			}
			ExceptionHandler annotation =
				method.getAnnotation(ExceptionHandler.class);
			if (annotation == null) {
				continue;
			}
			responseStatusResolver.validate(method, controllerType);

			if (Modifier.isStatic(method.getModifiers())) {
				throw new BeansException(
					"@ExceptionHandler method must not be static: "
						+ method.toGenericString()
				);
			}
			if (annotation.value().length == 0) {
				throw new BeansException(
					"@ExceptionHandler must declare exception types: "
						+ method.toGenericString()
				);
			}
			validateParameters(method, annotation.value());
			for (Class<? extends Exception> type : annotation.value()) {
				Method previous = mappings.putIfAbsent(type, method);
				if (previous != null && !previous.equals(method)) {
					throw new BeansException(
						"Ambiguous @ExceptionHandler for "
							+ type.getName()
							+ ": " + previous.toGenericString()
							+ " conflicts with " + method.toGenericString()
					);
				}
			}
		}
	}

	private void validateVisibility(Class<?> controllerType) {
		for (Class<?> type = controllerType;
		     type != null && type != Object.class;
		     type = type.getSuperclass()) {
			for (Method method : type.getDeclaredMethods()) {
				if (method.isAnnotationPresent(ExceptionHandler.class) && !Modifier.isPublic(method.getModifiers())) {
					throw new BeansException(
						"@ExceptionHandler method must be public: "
							+ method.toGenericString()
					);
				}
			}
		}
	}

	private void validateParameters(
		Method method,
		Class<? extends Exception>[] declaredTypes
	) {
		for (Class<?> parameterType : method.getParameterTypes()) {
			if (parameterType == HttpServletRequest.class || parameterType == HttpServletResponse.class) {
				continue;
			}
			if (!Throwable.class.isAssignableFrom(parameterType)) {
				throw new BeansException(
					"Unsupported @ExceptionHandler parameter: "
						+ parameterType.getName()
						+ " in " + method.toGenericString()
				);
			}
			for (Class<? extends Exception> declaredType : declaredTypes) {
				if (!parameterType.isAssignableFrom(declaredType)) {
					throw new BeansException(
						"Parameter " + parameterType.getName()
							+ " cannot accept " + declaredType.getName()
							+ " in " + method.toGenericString()
					);
				}
			}
		}
	}

	public Method resolveMethod(Exception exception) {
		for (Class<?> type = exception.getClass();
		     type != null && Exception.class.isAssignableFrom(type);
		     type = type.getSuperclass()) {
			Method method = mappings.get(type);

			if (method != null) {
				return method;
			}
		}
		return null;
	}

}