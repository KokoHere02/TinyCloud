package org.springframework.web;

public record ErrorResponse(
	int status,
	String message,
	String path
) {
}
