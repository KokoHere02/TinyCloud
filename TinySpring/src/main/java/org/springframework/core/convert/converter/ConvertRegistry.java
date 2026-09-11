package org.springframework.core.convert.converter;

/**
 * @author hch
 * @date 2026/9/11
 */
public interface ConvertRegistry {

	void addConverter(Converter<?, ?> converter);

	void addConvertFactory(ConverterFactory<?, ?> converterFactory);

	void addConverter(GenericConverter genericConverter);
}