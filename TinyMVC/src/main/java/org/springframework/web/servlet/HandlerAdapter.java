package org.springframework.web.servlet;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * @author hch
 * @date 2026/10/2
 */
public interface HandlerAdapter {

	boolean supports(Object handler);

	ModelAndView handle(
		HttpServletRequest request,
		HttpServletResponse response,
		Object handler
		) throws Exception;

}
