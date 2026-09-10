package org.springframework.core.convert;

/**
 * @author hch
 * @date 2026/9/10
 */
public interface ConversionService {

	boolean canConvert(Class<?> source, Class<?> targetType);

	<T> T convert(Object source, Class<T> targetType);
}
