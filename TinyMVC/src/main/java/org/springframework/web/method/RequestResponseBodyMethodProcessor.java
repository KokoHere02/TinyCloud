package org.springframework.web.method;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;

import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.annotations.RequestBody;
import org.springframework.web.annotations.ResponseBody;
import org.springframework.web.bind.RequestParameterException;
import org.springframework.web.http.HttpMessageConverter;
import org.springframework.web.http.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.servlet.ModelAndView;

/**
 * @author hch
 * @date 2026/10/3
 */
public class RequestResponseBodyMethodProcessor
	implements HandlerMethodArgumentResolver, HandlerMethodReturnValueHandler{

	private final HttpMessageConverter httpMessageConverter = new MappingJackson2HttpMessageConverter();
	@Override
	public boolean supportsParameter(Parameter parameter) {
		return parameter.isAnnotationPresent(RequestBody.class);
	}

	@Override
	public Object resolveArgument(
		Parameter parameter,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception {
		RequestBody annotation =
			parameter.getAnnotation(RequestBody.class);

		if (annotation == null) {
			throw new IllegalStateException(
				"Parameter is not annotated with @RequestBody: "
					+ parameter
			);
		}

		Object value = httpMessageConverter.read(
			parameter.getParameterizedType(),
			request
		);
		if (value == null) {
			if (annotation.required()) {
				throw new RequestParameterException(
					"Required JSON request body is missing or null"
				);
			}
			if (parameter.getType().isPrimitive()) {
				throw new RequestParameterException(
					"Null request body cannot be assigned to primitive type: "
						+ parameter.getType().getName()
				);
			}
		}


		return value;
	}

	@Override
	public boolean supportsReturnType(Method method, Class<?> controllerType) {
		return method.isAnnotationPresent(ResponseBody.class)
			|| controllerType.isAnnotationPresent(ResponseBody.class);
	}

	@Override
	public ModelAndView handleReturnValue(
		Object returnValue,
		Method method,
		Class<?> controllerType,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception {
		if (!supportsReturnType(method, controllerType)) {
			throw new IllegalStateException(
				"Unsupported @ResponseBody type: " + returnValue.getClass()
			);
		}
		if (returnValue != null) {
			httpMessageConverter.write(returnValue, response);
		}
		return null;
	}

}