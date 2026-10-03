package org.springframework.web.method;

import java.lang.reflect.Method;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.servlet.ModelAndView;

/**
 * @author hch
 * @date 2026/10/3
 */
public interface HandlerMethodReturnValueHandler {

	boolean supportsReturnType(
		Method method,
		Class<?> controllerType
	);

	ModelAndView handleReturnValue(
		Object returnValue,
		Method method,
		Class<?> controllerType,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception;

}
