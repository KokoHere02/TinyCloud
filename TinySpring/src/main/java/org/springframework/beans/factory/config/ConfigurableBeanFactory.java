package org.springframework.beans.factory.config;

import org.springframework.beans.factory.BeanFactory;
import org.springframework.core.convert.ConversionService;

/**
 * @author hch
 * @date 2026/9/11
 */
public interface ConfigurableBeanFactory extends BeanFactory {

	ConversionService getConversionService();

	void setConversionService(ConversionService conversionService);

}