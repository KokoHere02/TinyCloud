package org.springframework.core.env;

/**
 * @author hch
 * @date 2026/10/20
 */
public interface Environment {

	String getProperty(String key);

	String getProperty(String key, String defaultValue);

	<T> T getProperty(String key, Class<T> type);

	<T> T getProperty(
		String key, Class<T> type, T defaultValue
	);
}
