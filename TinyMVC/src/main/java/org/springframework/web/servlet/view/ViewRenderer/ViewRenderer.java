package org.springframework.web.servlet.view.ViewRenderer;

import java.util.List;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.View;
import org.springframework.web.servlet.view.ViewResolver;

/**
 * @author hch
 * @date 2026/10/4
 */
public final class ViewRenderer {
	private ViewRenderer() {
	}

	public static void render(
		ModelAndView mv,
		List<ViewResolver> resolvers,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception {
		String viewName = mv.getViewName();

		if (viewName == null || viewName.isBlank()) {
			throw new ServletException("View name must not be empty");
		}

		for (ViewResolver resolver : resolvers) {
			View view = resolver.resolveViewName(viewName);
			if (view != null) {
				view.render(mv.getModel(), request, response);
				return;
			}
		}
		throw new ServletException(
			"Cannot resolve view: " + viewName
		);

	}
}