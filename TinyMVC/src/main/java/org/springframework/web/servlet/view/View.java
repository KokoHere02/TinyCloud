package org.springframework.web.servlet.view;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * @author hch
 * @date 2026/10/2
 */
public interface View {

	void render(
		Map<String, ?> model,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception;
}
