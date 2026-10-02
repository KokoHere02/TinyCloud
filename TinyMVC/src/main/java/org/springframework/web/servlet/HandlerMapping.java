package org.springframework.web.servlet;

import jakarta.servlet.http.HttpServletRequest;

/**
 * @author hch
 * @date 2026/10/2
 */
public interface HandlerMapping {

	HandlerExecutionChain getHandler(HttpServletRequest request)
		throws Exception;
}