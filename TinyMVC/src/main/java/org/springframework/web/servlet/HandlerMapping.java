package org.springframework.web.servlet;

import jakarta.servlet.http.HttpServletRequest;

/**
 * @author hch
 * @date 2026/10/2
 */
public interface HandlerMapping {
	String URI_TEMPLATE_VARIABLES_ATTRIBUTE =
		HandlerMapping.class.getName() + ".uriTemplateVariables";

	HandlerExecutionChain getHandler(HttpServletRequest request)
		throws Exception;
}