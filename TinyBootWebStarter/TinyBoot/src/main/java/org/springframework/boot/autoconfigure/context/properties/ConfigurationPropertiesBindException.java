package org.springframework.boot.autoconfigure.context.properties;

import org.springframework.beans.BeansException;

/**
 * @author hch
 * @date 2026/10/27
 */
public class ConfigurationPropertiesBindException extends BeansException {

	public ConfigurationPropertiesBindException(
		String message,
		Throwable cause) {

		super(message, cause);
	}

}