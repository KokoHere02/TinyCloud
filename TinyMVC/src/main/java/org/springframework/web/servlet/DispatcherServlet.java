package org.springframework.web.servlet;

import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.web.bind.MethodNotAllowedException;
import org.springframework.web.bind.NoHandlerFoundException;
import org.springframework.web.enums.RequestMethod;
import org.springframework.web.method.HandlerExceptionResolver;
import org.springframework.web.servlet.mvc.OptionsHandler;
import org.springframework.web.servlet.view.View;
import org.springframework.web.servlet.view.ViewRenderer.ViewRenderer;
import org.springframework.web.servlet.view.ViewResolver;
import org.springframework.web.util.AllowedMethods;

/**
 * @author hch
 * @date 2026/10/2
 */
public class DispatcherServlet extends FrameworkServlet {

	private List<HandlerMapping> handlerMappings = List.of();
	private List<HandlerAdapter> handlerAdapters = List.of();
	private List<ViewResolver> viewResolvers = List.of();
	private List<HandlerExceptionResolver> resolvers = List.of();

	public DispatcherServlet() {
	}

	public DispatcherServlet(ConfigurableApplicationContext context) {
		super(context);
	}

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

		resolvers = context
			.getBeansOfType(HandlerExceptionResolver.class)
			.values()
			.stream()
			.sorted(Comparator.comparingInt(HandlerExceptionResolver::getOrder))
			.toList();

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
		HandlerExecutionChain chain = null;
		Object handler = null;
		Exception failure = null;
		try {
			chain = getHandler(request);
			if (chain == null) {
				throw new NoHandlerFoundException(request.getRequestURI());
			}

			handler = chain.getHandler();
			HandlerAdapter handlerAdapter = getHandlerAdapter(handler);
			if (!chain.applyPreHandle(request, response, handler)) {
				return;
			}

			ModelAndView mv = handlerAdapter.handle(request, response, handler);
			chain.applyPostHandle(request, response, mv);
			if (mv != null) {
				ViewRenderer.render(mv, viewResolvers, request, response);
			}
		} catch (Exception e) {
			failure = e;
			try {
				if (!processException(request, response, handler, e)) {
					throw e;
				}
			} catch (Exception processingFailure) {
				failure = processingFailure;
				throw processingFailure;
			}

		} catch (Throwable e) {
			ServletException wrapped =
				new ServletException("Handler dispatch failed", e);
			failure = wrapped;
			throw wrapped;
		} finally {
			if (chain != null) {
				chain.triggerAfterCompletion(request, response, failure);
			}
		}
	}

	private boolean processException(
		HttpServletRequest request,
		HttpServletResponse response,
		Object handler,
		Exception exception
	) throws Exception {
		Exception current = exception;

		for (HandlerExceptionResolver resolver : resolvers) {
			if (response.isCommitted()) {
				break;
			}
			try {
				if (resolver.resolveException(
					request, response, handler, current)) {
					return true;
				}
			} catch (Exception resolverFailure) {
				if (resolverFailure != current) {
					resolverFailure.addSuppressed(current);
				}
				current = resolverFailure;
			}
		}
		if (current != exception) {
			throw current;
		}
		return false;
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
		Set<RequestMethod> allowedMethods =
			EnumSet.noneOf(RequestMethod.class);
		boolean methodMismatch = false;

		for (HandlerMapping handlerMapping : handlerMappings) {
			try {
				HandlerExecutionChain chain = handlerMapping.getHandler(request);
				if (chain != null) {
					return chain;
				}
			} catch (MethodNotAllowedException e) {
				methodMismatch = true;
				Collections.addAll(allowedMethods, e.getMethods());
			}
		}
		if (!methodMismatch) {
			return null;
		}
		Set<RequestMethod> completed =
			AllowedMethods.complete(allowedMethods);
		if ("OPTIONS".equals(request.getMethod())) {
			return new HandlerExecutionChain(
				new OptionsHandler(
					AllowedMethods.format(completed)
				)
			);
		}
		throw new MethodNotAllowedException(
			request.getRequestURI(),
			completed.toArray(RequestMethod[]::new)
		);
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
