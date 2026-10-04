package org.springframework.beans.factory.config;

import java.lang.reflect.Constructor;

import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValues;

/**
 * @author hch
 * @date 2026/9/15
 */
public interface InstantiationAwareBeanPostProcessor extends BeanPostProcessor {

	Object postProcessBeforeInstantiation(Class<?> beanClass, String beanName) throws BeansException;

	boolean postProcessAfterInstantiation(Object bean, String beanName) throws BeansException;

	PropertyValues postProcessPropertyValues(PropertyValues pvs, Object bean, String beanName);

	default Object getEarlyBeanReference(Object bean, String beanName) {
		return bean;
	}

	default Constructor<?>[] determineCandidateConstructors(
		Class<?> beanClass,
		String beanName) throws BeansException {
		return null;
	}
}
