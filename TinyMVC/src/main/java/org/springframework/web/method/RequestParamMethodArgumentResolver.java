package org.springframework.web.method;

import java.lang.reflect.Parameter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.annotations.RequestParam;
import org.springframework.web.bind.RequestParameterException;

/**
 * @author hch
 * @date 2026/10/3
 */
public class RequestParamMethodArgumentResolver implements HandlerMethodArgumentResolver{

	private final RequestParamConverter converter = new RequestParamConverter();

	@Override
	public boolean supportsParameter(Parameter parameter) {
		return parameter.isAnnotationPresent(RequestParam.class);
	}

	@Override
	public Object resolveArgument(
		Parameter parameter,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception {
		RequestParam annotation = parameter.getAnnotation(RequestParam.class);
		String name = annotation.value();
		Class<?> type = parameter.getType();
		if (name.isBlank()) {
			throw new IllegalStateException(
				"@RequestParam name must not be blank: " + parameter
			);
		}
		if (!converter.supports(type)) {
			throw new IllegalStateException(
				"Unsupported @RequestParam type: " + type.getName()
			);
		}
		String value = request.getParameter(name);
		if (value == null) {
			boolean hasDefault = !RequestParam.DEFAULT_NONE.equals(
				annotation.defaultValue()
			);
			if (hasDefault) {
				return convertDefault(annotation.defaultValue(), type, name);
			}
			if (annotation.required()) {
				throw new RequestParameterException(
					"Missing required request parameter: " + name
				);
			}
			if (type.isPrimitive()) {
				throw new RequestParameterException(
					"Missing request parameter '" + name
						+ "': primitive type cannot accept null"
				);
			}
			return null;

		}
		return converter.convert(value, type, name);
	}
	private Object convertDefault(
		String value,
		Class<?> type,
		String name) {

		try {
			return converter.convert(value, type, name);
		} catch (RequestParameterException e) {
			// 默认值由开发者配置，配置错误不应返回客户端 400。
			throw new IllegalStateException(
				"Invalid default value for request parameter: " + name,
				e
			);
		}
	}

}