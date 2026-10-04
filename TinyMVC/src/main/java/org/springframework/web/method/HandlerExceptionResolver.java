package org.springframework.web.method;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * @author hch
 * @date 2026/10/3
 */
public interface HandlerExceptionResolver {

	boolean resolveException(
		HttpServletRequest request,
		HttpServletResponse response,
		Object handler,
		Exception exception
	) throws Exception;

	default int getOrder() {
		return 0;
	}

}
