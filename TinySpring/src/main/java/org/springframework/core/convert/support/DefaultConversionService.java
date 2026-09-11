package org.springframework.core.convert.support;

import org.springframework.core.convert.converter.ConvertRegistry;

/**
 * @author hch
 * @date 2026/9/10
 */
public class DefaultConversionService extends GenericConversionService{

	public DefaultConversionService() {
	}

	public void addConvertFactory(ConvertRegistry convertRegistry) {
		convertRegistry.addConvertFactory(new StringToNumberConverterFactory());
	}

}