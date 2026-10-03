package org.springframework.web.method;

import java.lang.reflect.Parameter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * @author hch
 * @date 2026/10/3
 */
public interface HandlerMethodArgumentResolver {

	boolean supportsParameter(Parameter parameter);

	Object resolveArgument(
		Parameter parameter,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception;
}
