package org.springframework.web.enums;

public enum RequestMethod {
	GET, HEAD, POST, PUT, PATCH, DELETE, OPTIONS, TRACE;

	public static RequestMethod converRequestMethod(String method) {
		if ("get".equalsIgnoreCase(method)) {
			return GET;
		} else if ("post".equalsIgnoreCase(method)) {
			return POST;
		} else if ("put".equalsIgnoreCase(method)) {
			return PUT;
		} else if ("patch".equalsIgnoreCase(method)) {
			return PATCH;
		} else if ("delete".equalsIgnoreCase(method)) {
			return DELETE;
		} else if ("options".equalsIgnoreCase(method)) {
			return OPTIONS;
		} else if ("head".equalsIgnoreCase(method)) {
			return HEAD;
		} else if ("trace".equalsIgnoreCase(method)) {
			return TRACE;
		}
		throw new IllegalArgumentException("Unsupported type: " +  method);
	}
}
