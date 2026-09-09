package org.springframework.beans.factory;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultSingletonBeanRegistry;

/**
 * @author hch
 * @date 2026/9/9
 */
public abstract class AbstractBeanFactory extends DefaultSingletonBeanRegistry implements BeanFactory {

	@Override
	public Object getBean(String name) throws InstantiationException, IllegalAccessException {
		Object bean = getSingleton(name);

		if (bean != null) {
			return bean;
		}

		BeanDefinition beanDefinition = getBeanDefinition(name);
		return createBean(name, beanDefinition);
	}

	protected abstract BeanDefinition getBeanDefinition(String name);

	protected abstract Object createBean(String name, BeanDefinition beanDefinition) throws InstantiationException, IllegalAccessException;

}