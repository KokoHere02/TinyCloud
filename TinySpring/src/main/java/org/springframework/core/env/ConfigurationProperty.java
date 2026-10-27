package org.springframework.core.env;

public record ConfigurationProperty(
	String name,
	Object value,
	String sourceName
) {
}
