package org.springframework.beans.factory.config;

import org.springframework.beans.factory.HierarchicalBeanFactory;
import org.springframework.core.convert.ConversionService;
import org.springframework.utils.StringValueResolver;

/**
 * @author hch
 * @date 2026/9/11
 */
public interface ConfigurableBeanFactory extends HierarchicalBeanFactory, SingletonBeanRegistry {

	ConversionService getConversionService();

	void destroySingletons();

	void setConversionService(ConversionService conversionService);

	void addEmbeddedValueResolver(StringValueResolver stringValueResolver);

	void addBeanPostProcessor(BeanPostProcessor beanPostProcessor);

	String resoleEmbeddedValue(String value);

}