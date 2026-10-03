package org.springframework.web.method;

import java.lang.reflect.Method;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.annotations.ResponseBody;
import org.springframework.web.servlet.ModelAndView;

/**
 * @author hch
 * @date 2026/10/3
 */
public class ModelAndViewReturnValueHandler implements HandlerMethodReturnValueHandler{

	@Override
	public boolean supportsReturnType(Method method, Class<?> controllerType) {
		ResponseBody annotation = method.getAnnotation(ResponseBody.class);
		return (!controllerType.isAnnotationPresent(ResponseBody.class)) && annotation == null;
	}

	@Override
	public ModelAndView handleReturnValue(
		Object returnValue,
		Method method,
		Class<?> controllerType,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception {
		return toModelAndView(returnValue, method);
	}

	private ModelAndView toModelAndView(Object result, Method method) throws ServletException {
		if (result == null) {
			return null;
		}
		if (result instanceof ModelAndView modelAndView) {
			return modelAndView;
		}
		if (result instanceof String viewName) {
			return new ModelAndView(viewName);
		}
		throw new ServletException(
			"Unsupported controller return type: "
				+ result.getClass().getName()
				+ ", method: " + method.toGenericString()
		);

	}

}