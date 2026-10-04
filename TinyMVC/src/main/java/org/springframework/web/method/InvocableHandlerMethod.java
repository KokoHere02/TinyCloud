package org.springframework.web.method;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.List;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.BeanFactory;

/**
 * @author hch
 * @date 2026/10/3
 */
public class InvocableHandlerMethod {

	private final List<HandlerMethodArgumentResolver> resolvers;
	public static final String CONTROLLER_ATTRIBUTE =
		InvocableHandlerMethod.class.getName() + ".controller";

	public InvocableHandlerMethod(List<HandlerMethodArgumentResolver> resolvers) {
		this.resolvers = List.copyOf(resolvers);
	}

	public Object invoke(
		HandlerMethod handlerMethod,
		BeanFactory beanFactory,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception {
		request.setAttribute(CONTROLLER_ATTRIBUTE, null);
		Method method = handlerMethod.getMethod();
		Parameter[] parameters = method.getParameters();
		Object[] arguments = new Object[parameters.length];
		for (int i = 0; i < parameters.length; i++) {
			arguments[i] = resolveArgument(
				parameters[i], request, response
			);
		}
		Object controller = beanFactory.getBean(handlerMethod.getBeanName());
		request.setAttribute(
			CONTROLLER_ATTRIBUTE,
			new ControllerInvocation(handlerMethod, controller)
		);
		try {
			return method.invoke(controller,arguments);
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

	private Object resolveArgument(
		Parameter parameter,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception {
		for (HandlerMethodArgumentResolver resolver : resolvers) {
			if (resolver.supportsParameter(parameter)) {
				return resolver.resolveArgument(parameter, request ,response);
			}
		}
		throw new ServletException( "No argument resolver for " + parameter
			+ " in " + parameter.getDeclaringExecutable());
	}

	public record ControllerInvocation(
		HandlerMethod handler,
		Object controller
	) {
	}

}