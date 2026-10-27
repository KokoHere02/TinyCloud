package org.springframework.core.env;

import java.util.Objects;

import org.apache.commons.lang3.ClassUtils;

import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.utils.StringValueResolver;

/**
 * @author hch
 * @date 2026/10/20
 */
public class StandardEnvironment implements ConfigurableEnvironment {

	private final MutablePropertySources propertySources =
		new MutablePropertySources();
	private final ConversionService conversionService;
	private final StringValueResolver environmentPlaceholderResolver;

	public StandardEnvironment(ConversionService conversionService) {
		this.conversionService =
			Objects.requireNonNull(conversionService);
		this.environmentPlaceholderResolver =
			new EnvironmentPlaceholderResolver(
				this::getRawStringProperty);
	}
	public StandardEnvironment() {
		this(new DefaultConversionService());
	}

	@Override
	public String getProperty(String key) {
		String value = getRawStringProperty(key);
		return value == null
			? null
			: environmentPlaceholderResolver
			.resolveStringValue(value);
	}

	@Override
	public String getProperty(String key, String defaultValue) {
		String value = getProperty(key);
		return value == null ? defaultValue : value;
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T> T getProperty(String key, Class<T> type) {
		Class<T> targetType =
			(Class<T>) ClassUtils.primitiveToWrapper(type);

		Object value = getRawProperty(key);
		if (value == null) {
			return null;
		}
		if (value instanceof String text) {
			value = environmentPlaceholderResolver
				.resolveStringValue(text);
		}
		if (targetType.isInstance(value)) {
			return targetType.cast(value);
		}
		if (!conversionService.canConvert(
			value.getClass(), targetType)) {
			throw new IllegalArgumentException(
				"Cannot convert property '" + key
					+ "' to " + targetType.getName());
		}
		return conversionService.convert(value, targetType);
	}

	@Override
	public <T> T getProperty(String key, Class<T> type, T defaultValue) {
		T value = getProperty(key, type);
		return value == null ? defaultValue : value;
	}

	private Object getRawProperty(String key) {
		for (PropertySource<?> source : propertySources.getSources()) {
			Object value = source.getProperty(key);

			if (value != null) {
				return value;
			}
		}

		return null;
	}

	private String getRawStringProperty(String key) {
		Object value = getRawProperty(key);
		return value == null ? null : value.toString();
	}

	public MutablePropertySources getPropertySources() {
		return propertySources;
	}

	@Override
	public ConversionService getConversionService() {
		return conversionService;
	}

	@Override
	public String resolvePlaceholders(String value) {
		return environmentPlaceholderResolver.resolveStringValue(value);
	}

}
