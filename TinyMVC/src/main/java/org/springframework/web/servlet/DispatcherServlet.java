package org.springframework.web.servlet;

import java.util.List;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.ApplicationContext;

/**
 * @author hch
 * @date 2026/10/2
 */
public class DispatcherServlet extends FrameworkServlet{

	private List<HandlerMapping> handlerMappings = List.of();
	private List<HandlerAdapter> handlerAdapters = List.of();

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
			ModelAndView modelAndView = handlerAdapter.handle(request, response, handler);
			chain.applyPostHandle(request, response, modelAndView);

			if (modelAndView != null) {
				throw new ServletException(
					"View rendering is not supported yet"
				);
			}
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