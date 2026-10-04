package org.springframework.web.servlet.view;

import java.util.Map;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * @author hch
 * @date 2026/10/2
 */
public class InternalResourceView implements View {
	private final String url;

	public InternalResourceView(String url) {
		this.url = url;
	}

	@Override
	public void render(
		Map<String, ?> model,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception {
		for (Map.Entry<String, ?> entry : model.entrySet()) {
			request.setAttribute(entry.getKey(), entry.getValue());
		}
		RequestDispatcher dispatcher = request.getRequestDispatcher(url);
		if (dispatcher == null) {
			throw new ServletException("Cannot forward to view: " + url);
		}
		dispatcher.forward(request, response);
	}

}