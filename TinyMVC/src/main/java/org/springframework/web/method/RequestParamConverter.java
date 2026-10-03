package org.springframework.web.method;

import org.springframework.web.bind.RequestParameterException;

/**
 * @author hch
 * @date 2026/10/3
 */
public class RequestParamConverter {

	public boolean supports(Class<?> type) {
		return type == String.class
			|| type == int.class || type == Integer.class
			|| type == long.class || type == Long.class
			|| type == double.class || type == Double.class
			|| type == boolean.class || type == Boolean.class;
	}

	public Object convert(String value, Class<?> type, String name)
	throws RequestParameterException {
		if (!supports(type)) {
			throw new IllegalStateException(
				"Unsupported @RequestParam type: " + type.getName()
			);
		}
		if (type == String.class) {
			return value;
		}
		try {
			if (type == int.class || type == Integer.class) {
				return Integer.valueOf(value);
			}

			if (type == long.class || type == Long.class) {
				return Long.valueOf(value);
			}

			if (type == double.class || type == Double.class) {
				return Double.valueOf(value);
			}

			if ("true".equalsIgnoreCase(value)) {
				return true;
			}

			if ("false".equalsIgnoreCase(value)) {
				return false;
			}

			throw new IllegalArgumentException(
				"Boolean value must be true or false"
			);
		} catch (IllegalArgumentException e) {
			throw new RequestParameterException(
				"Request parameter '" + name
					+ "' cannot be converted to " + type.getSimpleName(),
				e
			);
		}
	}
}