package org.springframework.web.servlet.mvc;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.servlet.ModelAndView;

/**
 * @author hch
 * @date 2026/10/2
 */
public interface Controller {

	ModelAndView handleRequest(
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception;

}
