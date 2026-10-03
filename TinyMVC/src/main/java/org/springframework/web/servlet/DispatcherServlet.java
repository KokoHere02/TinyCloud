package org.springframework.web.servlet;

import java.util.List;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.ApplicationContext;
import org.springframework.web.bind.RequestParameterException;
import org.springframework.web.bind.UnsupportedMediaTypeException;
import org.springframework.web.servlet.view.View;
import org.springframework.web.servlet.view.ViewResolver;

/**
 * @author hch
 * @date 2026/10/2
 */
public class DispatcherServlet extends FrameworkServlet{

	private List<HandlerMapping> handlerMappings = List.of();
	private List<HandlerAdapter> handlerAdapters = List.of();
	private List<ViewResolver> viewResolvers = List.of();

	@Override
	protected void doService(HttpServletRequest request, HttpServletResponse response) throws Exception {
		doDispatcher(request, response);
	}

	@Override
	protected void onRefresh(ApplicationContext context) throws ServletException {
		handlerAdapters = List.copyOf(
			context.getBeansOfType(HandlerAdapter.class).values()
		);

		handlerMappings = List.copyOf(
			context.getBeansOfType(HandlerMapping.class).values()
		);
		viewResolvers = List.copyOf(
			context.getBeansOfType(ViewResolver.class).values()
		);

		if (handlerMappings.isEmpty() || handlerAdapters.isEmpty()) {
			throw new ServletException(
				"HandlerMapping and HandlerAdapter must be configured"
			);
		}
	}

	protected void doDispatcher(
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception {
		HandlerExecutionChain chain = getHandler(request);
		if (chain == null) {
			response.sendError(HttpServletResponse.SC_NOT_FOUND);
			return;
		}
		Exception failure = null;
		try {

			Object handler = chain.getHandler();
			HandlerAdapter handlerAdapter = getHandlerAdapter(handler);
			if (!chain.applyPreHandle(request, response, handler)) {
				return;
			}

			ModelAndView mv = handlerAdapter.handle(request, response, handler);
			chain.applyPostHandle(request, response, mv);
			if (mv != null) {
				render(mv, request, response);
			}
		} catch (RequestParameterException e) {
			failure = e;
			response.sendError(
				HttpServletResponse.SC_BAD_REQUEST,
				e.getMessage()
			);
		} catch (UnsupportedMediaTypeException e) {
			failure = e;
			response.sendError(
				HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE,
				e.getMessage()
			);
		} catch (Exception e) {
			failure = e;
			throw e;
		} catch (Throwable e) {
			ServletException wrapped =
				new ServletException("Handler dispatch failed", e);
			failure = wrapped;
			throw wrapped;
		} finally {
			chain.triggerAfterCompletion(request, response, failure);
		}
	}

	protected void render(
		ModelAndView mv,
		HttpServletRequest request,
		HttpServletResponse response
	) throws Exception{
		String viewName = mv.getViewName();
		if (viewName == null || viewName.isBlank()) {
			throw new ServletException("View name must not be empty");
		}
		for (ViewResolver resolver : viewResolvers) {
			View view = resolver.resolveViewName(viewName);
			if (view != null) {
				view.render(mv.getModel(), request, response);
				return;
			}
		}
		throw new ServletException("Cannot resolve view: " + viewName);

	}

	protected HandlerExecutionChain getHandler(HttpServletRequest request) throws Exception {
		for (HandlerMapping handlerMapping : handlerMappings) {
			HandlerExecutionChain handler = handlerMapping.getHandler(request);
			if (handler != null) {
				return handler;
			}
		}
		return null;
	}

	protected HandlerAdapter getHandlerAdapter(Object handler) throws ServletException {
		for (HandlerAdapter handlerAdapter : handlerAdapters) {
			if (handlerAdapter.supports(handler)) {
				return handlerAdapter;
			}
		}
		throw new ServletException(
			"No HandlerAdapter for " + handler.getClass().getName()
		);
	}

}