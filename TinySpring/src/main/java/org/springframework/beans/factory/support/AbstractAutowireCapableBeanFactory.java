package org.springframework.beans.factory.support;

import java.lang.reflect.InvocationTargetException;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.AbstractBeanFactory;

/**
 * @author hch
 * @date 2026/9/9
 */
public abstract class AbstractAutowireCapableBeanFactory extends AbstractBeanFactory {

	@Override
	protected Object createBean(String name, BeanDefinition beanDefinition) {
		Object bean = null;

		try {
			bean = beanDefinition.getBeanClass().getDeclaredConstructor().newInstance();
		} catch (InvocationTargetException | NoSuchMethodException | InstantiationException | IllegalAccessException e) {
			throw new BeansException("Instantiation of bean failed", e);
		}
		addSingleton(name, bean);
		return bean;
	}

}