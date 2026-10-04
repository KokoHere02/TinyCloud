package org.springframework.web.method;

import java.lang.reflect.Method;
import java.util.List;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.servlet.ModelAndView;

/**
 * @author hch
 * @date 2026/10/4
 */
public class HandlerMethodReturnValueProcessor {

	private final ResponseStatusResolver responseStatusResolver = new ResponseStatusResolver();
	private final List<HandlerMethodReturnValueHandler> handlers =
		List.of(
			new RequestResponseBodyMethodProcessor(),
			new ModelAndViewReturnValueHandler()
		);

	public ModelAndView process(
		Object result,
		Method method,
		Class<?> controllerType,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception {
		for (HandlerMethodReturnValueHandler handler : handlers) {
			if (handler.supportsReturnType(method, controllerType)) {
				if (response.isCommitted()) {
					return null;
				}
				Integer status = responseStatusResolver.resolveStatus(method, controllerType);
				if (status != null) {
					response.setStatus(status);
					if (status == 204) {
						return null;
					}
				}
				return handler.handleReturnValue(result, method, controllerType, request, response);
			}
		}
		throw new ServletException(
			"No return value handler for " + method.toGenericString()
		);
	}
}