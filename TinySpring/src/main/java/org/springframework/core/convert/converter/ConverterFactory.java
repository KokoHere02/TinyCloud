package org.springframework.core.convert.converter;

/**
 * @author hch
 * @date 2026/9/10
 */
public interface ConverterFactory<S, R> {

	<T extends R> Converter<S, T> getConverter(Class<T> targetType);

}
