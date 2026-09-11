package org.springframework.beans.factory;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.beans.factory.support.DefaultSingletonBeanRegistry;
import org.springframework.core.convert.ConversionService;

/**
 * @author hch
 * @date 2026/9/9
 */
public abstract class AbstractBeanFactory extends DefaultSingletonBeanRegistry implements ConfigurableBeanFactory {

	private ConversionService conversionService;

	@Override
	public Object getBean(String name) throws InstantiationException, IllegalAccessException {
		Object bean = getSingleton(name);

		if (bean != null) {
			return bean;
		}

		BeanDefinition beanDefinition = getBeanDefinition(name);
		return createBean(name, beanDefinition);
	}

	@Override
	public ConversionService getConversionService() {
		return conversionService;
	}

	@Override
	public void setConversionService(ConversionService conversionService) {
		this.conversionService = conversionService;
	}

	protected abstract BeanDefinition getBeanDefinition(String name);

	protected abstract Object createBean(String name, BeanDefinition beanDefinition) throws InstantiationException, IllegalAccessException;

}