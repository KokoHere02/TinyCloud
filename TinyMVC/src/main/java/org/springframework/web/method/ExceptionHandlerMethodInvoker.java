package org.springframework.web.method;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * @author hch
 * @date 2026/10/4
 */
public class ExceptionHandlerMethodInvoker {

	public Object invoke(
		Object controller,
		Method method,
		Exception exception,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception {

		Class<?>[] parameterTypes = method.getParameterTypes();
		Object[] arguments = new Object[parameterTypes.length];
		for (int i = 0; i < parameterTypes.length; i++) {
			Class<?> type = parameterTypes[i];

			if (type == HttpServletRequest.class) {
				arguments[i] = request;
			} else if (type == HttpServletResponse.class) {
				arguments[i] = response;
			} else if (Throwable.class.isAssignableFrom(type)
				&& type.isInstance(exception)) {
				arguments[i] = exception;
			} else {
				throw new IllegalStateException(
					"Unsupported exception handler parameter: "
						+ type.getName()
				);
			}
		}
		try {
			return method.invoke(controller, arguments);
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause();

			if (cause instanceof Exception failure) {
				throw failure;
			}

			if (cause instanceof Error error) {
				throw error;
			}

			throw new ServletException(
				"Exception handler invocation failed: "
					+ method.toGenericString(),
				cause
			);
		}

	}
}