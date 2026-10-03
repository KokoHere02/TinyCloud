package org.springframework.web.bind;

public class UnsupportedMediaTypeException extends RuntimeException {

	public UnsupportedMediaTypeException(String message) {
		super(message);
	}

	public UnsupportedMediaTypeException(String message, Throwable e) {
		super(message, e);
	}

}
