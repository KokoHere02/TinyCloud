package org.springframework.web.bind;

import org.springframework.web.enums.RequestMethod;

public class MethodNotAllowedException extends RuntimeException {
	private String path;
	private RequestMethod[] methods;

	public MethodNotAllowedException(String path, RequestMethod[] methods) {
	  super("Method not allowed for path: " + path);
		this.path = path;
		this.methods = methods.clone();
	}

	public String getPath() {
		return path;
	}

	public RequestMethod[] getMethods() {
		return methods;
	}

}
