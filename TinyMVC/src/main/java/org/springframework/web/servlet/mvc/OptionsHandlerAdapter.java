package org.springframework.web.servlet.mvc;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.servlet.HandlerAdapter;
import org.springframework.web.servlet.ModelAndView;

/**
 * @author hch
 * @date 2026/10/5
 */
public class OptionsHandlerAdapter implements HandlerAdapter {

	@Override
	public boolean supports(Object handler) {
		return handler instanceof OptionsHandler;
	}

	@Override
	public ModelAndView handle(
		HttpServletRequest request,
		HttpServletResponse response,
		Object handler
	) throws Exception {

		OptionsHandler options = (OptionsHandler) handler;

		response.setStatus(HttpServletResponse.SC_OK);
		response.setHeader("Allow", options.allowHeader());

		return null;
	}

}