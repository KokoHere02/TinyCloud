package org.springframework.core.convert.support;

import org.springframework.core.convert.converter.ConvertRegistry;

/**
 * @author hch
 * @date 2026/9/10
 */
public class DefaultConversionService extends GenericConversionService{

	public DefaultConversionService() {
		addConvertFactory(new StringToNumberConverterFactory());
		addConverter(new StringToBooleanConverter());
		addConvertFactory(new StringToEnumConverterFactory());
	}

	public void addConvertFactory(ConvertRegistry convertRegistry) {
		convertRegistry.addConvertFactory(new StringToNumberConverterFactory());
	}

}
