package org.springframework.core.env;

import org.springframework.core.convert.ConversionService;

/**
 * @author hch
 * @date 2026/10/27
 */
public interface ConfigurableEnvironment extends Environment{

	MutablePropertySources getPropertySources();

	ConversionService getConversionService();

	String resolvePlaceholders(String value);
}