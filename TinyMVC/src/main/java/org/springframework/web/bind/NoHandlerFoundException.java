package org.springframework.web.bind;

public class NoHandlerFoundException extends RuntimeException {

	private String path;

	public NoHandlerFoundException(String path) {
		super("Routes with failed path matching: " + path);
		this.path = path;
	}

	public NoHandlerFoundException(String message, Throwable e) {
		super(message, e);
	}

}
