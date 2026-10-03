package org.springframework.web.bind;

/**
 * @author hch
 * @date 2026/10/3
 */
public class RequestParameterException extends Exception {

	public RequestParameterException(String message) {
		super(message);
	}

	public RequestParameterException(String message, Throwable cause) {
		super(message, cause);
	}
}