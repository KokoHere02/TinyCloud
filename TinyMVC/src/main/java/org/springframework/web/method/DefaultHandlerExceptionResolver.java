package org.springframework.web.method;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.InvalidPathVariableEncodingException;
import org.springframework.web.bind.MethodNotAllowedException;
import org.springframework.web.bind.NoHandlerFoundException;
import org.springframework.web.bind.RequestParameterException;
import org.springframework.web.bind.UnsupportedMediaTypeException;
import org.springframework.web.enums.RequestMethod;
import org.springframework.web.http.HttpMessageConverter;
import org.springframework.web.http.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.util.AllowedMethods;

/**
 * @author hch
 * @date 2026/10/3
 */
public class DefaultHandlerExceptionResolver implements HandlerExceptionResolver {

	private static final Log logger = LogFactory.getLog(DefaultHandlerExceptionResolver.class);

	private final HttpMessageConverter messageConverter = new MappingJackson2HttpMessageConverter();

	@Override
	public boolean resolveException(
		HttpServletRequest request,
		HttpServletResponse response,
		Object handler,
		Exception exception
	) throws Exception {
		try {
			ErrorResponse errorResponse = null;
			if (response.isCommitted()) {
				return false;
			}
			response.resetBuffer();
			String requestURI = request.getRequestURI();
			if (exception instanceof RequestParameterException parameterException) {
				errorResponse = new ErrorResponse(400, parameterException.getMessage(), requestURI);
			} else if (exception instanceof InvalidPathVariableEncodingException variableEncodingException) {
				errorResponse = new ErrorResponse(400, variableEncodingException.getMessage(), requestURI);
			} else if (exception instanceof NoHandlerFoundException handlerFoundException) {
				errorResponse = new ErrorResponse(404, handlerFoundException.getMessage(), requestURI);
			} else if (exception instanceof MethodNotAllowedException methodNotAllowedException){

				Set<RequestMethod> allowed = AllowedMethods.complete(
					Arrays.asList(methodNotAllowedException.getMethods())
				);
				response.setHeader(
					"Allow",
					AllowedMethods.format(allowed)
				);
				errorResponse = new ErrorResponse(405, methodNotAllowedException.getMessage(), requestURI);
			} else if (exception instanceof UnsupportedMediaTypeException unsupportedMediaTypeException) {
				errorResponse = new ErrorResponse(415, unsupportedMediaTypeException.getMessage(), requestURI);
			} else {
				logger.error("Request failed: " + requestURI, exception);
				errorResponse = new ErrorResponse(500, "Server Error", requestURI);
			}
			response.setStatus(errorResponse.status());
			messageConverter.write(errorResponse, response);
			return true;
		} catch (Exception writeFailure) {
			RuntimeException failure = new RuntimeException(
				"Failed to write error response",
				writeFailure
			);
			if (writeFailure != exception) {
				failure.addSuppressed(exception);
			}

			throw failure;
		}
	}

	@Override
	public int getOrder() {
		return Integer.MAX_VALUE;
	}

}
