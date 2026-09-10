package org.springframework.beans.factory.support;

import java.lang.reflect.InvocationTargetException;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;

/**
 * @author hch
 * @date 2026/9/10
 */
public class SimpleInstantiationStrategy implements InstantiationStrategy{

	@Override
	public Object instantiation(BeanDefinition beanDefinition) throws BeansException {
		Class<?> beanClass = beanDefinition.getBeanClass();

		try {
			return beanClass.getDeclaredConstructor().newInstance();
		} catch (Exception e) {
			throw new BeansException("Failed to instantiate [" + beanClass.getName() + "]", e);
		}
	}

}