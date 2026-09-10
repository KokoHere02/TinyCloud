package org.springframework.core.convert.converter;

/**
 * @author hch
 * @date 2026/9/10
 */
public interface Converter<S, T> {

	T convert(S source);
}
