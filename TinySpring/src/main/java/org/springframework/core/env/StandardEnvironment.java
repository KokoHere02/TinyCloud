package org.springframework.core.env;

import java.util.Objects;

import org.apache.commons.lang3.ClassUtils;

import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;

/**
 * @author hch
 * @date 2026/10/20
 */
public class StandardEnvironment implements Environment {

	private final MutablePropertySources propertySources =
		new MutablePropertySources();
	private final ConversionService conversionService;

	public StandardEnvironment(ConversionService conversionService) {
		this.conversionService =
			Objects.requireNonNull(conversionService);
	}
	public StandardEnvironment() {
		this(new DefaultConversionService());
	}

	@Override
	public String getProperty(String key) {
		for (PropertySource<?> source : propertySources.getSources()) {
				Object value = source.getProperty(key);
			if (value != null) {
				return value.toString();
			}
		}
		return null;
	}

	@Override
	public String getProperty(String key, String defaultValue) {
		String value = getProperty(key);
		if (value != null) {
			return value;
		}
		return defaultValue;
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T> T getProperty(String key, Class<T> type) {
		Class<T> targetType =
			(Class<T>) ClassUtils.primitiveToWrapper(type);

		for (PropertySource<?> source : propertySources.getSources()) {
			Object value = source.getProperty(key);
			if (value == null) {
				continue;
			}
			// 已经是目标类型，直接返回。
			if (targetType.isInstance(value)) {
				return targetType.cast(value);
			}
			// 找到了属性，但无法转换，应当报错。
			if (!conversionService.canConvert(
				value.getClass(), targetType)) {
				throw new IllegalArgumentException(
					"Cannot convert property '" + key
						+ "' to " + targetType.getName());
			}
			return conversionService.convert(value, targetType);
		}
		return null;
	}

	@Override
	public <T> T getProperty(String key, Class<T> type, T defaultValue) {
		T value = getProperty(key, type);
		if (value != null) {
			return value;
		}
		return defaultValue;
	}

	public MutablePropertySources getPropertySources() {
		return propertySources;
	}

}
