package org.springframework.web.method;

import java.lang.reflect.Parameter;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.annotations.PathVariable;
import org.springframework.web.bind.RequestParameterException;
import org.springframework.web.servlet.HandlerMapping;

/**
 * @author hch
 * @date 2026/10/4
 */
public class PathVariableMethodArgumentResolver implements HandlerMethodArgumentResolver {

	private final RequestParamConverter converter =
		new RequestParamConverter();

	@Override
	public boolean supportsParameter(Parameter parameter) {
		return parameter.isAnnotationPresent(PathVariable.class);
	}

	@Override
	public Object resolveArgument(Parameter parameter, HttpServletRequest request, HttpServletResponse response) throws Exception {
		PathVariable annotation =
			parameter.getAnnotation(PathVariable.class);
		String name = annotation.value();
		Class<?> type = parameter.getType();
		if (name.isBlank()) {
			throw new IllegalStateException(
				"@PathVariable name must not be blank"
			);
		}

		if (!converter.supports(type)) {
			throw new IllegalStateException(
				"Unsupported @PathVariable type: " + type.getName()
			);
		}
		Object attribute = request.getAttribute(
			HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE
		);
		if (!(attribute instanceof Map<?, ?> variables)) {
			throw new IllegalStateException(
				"Path variables were not exposed by HandlerMapping"
			);
		}
		Object value = variables.get(name);
		if (!(value instanceof String text)) {
			throw new IllegalStateException(
				"Missing mapped path variable: " + name
			);
		}
		try {
			return converter.convert(text, type, name);
		} catch (RequestParameterException e) {
			throw new RequestParameterException(
				"Path variable '" + name
					+ "' cannot be converted to "
					+ type.getSimpleName(),
				e
			);
		}
	}

}