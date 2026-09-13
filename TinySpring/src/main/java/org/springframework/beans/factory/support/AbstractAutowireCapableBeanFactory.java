package org.springframework.beans.factory.support;

import java.lang.reflect.Field;

import org.apache.commons.beanutils.BeanUtils;
import org.apache.commons.lang3.reflect.FieldUtils;

import org.springframework.beans.PropertyValue;
import org.springframework.beans.PropertyValues;
import org.springframework.beans.factory.AutowireCapableBeanFactory;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.AbstractBeanFactory;
import org.springframework.beans.factory.config.BeanReference;
import org.springframework.core.convert.ConversionService;

/**
 * @author hch
 * @date 2026/9/9
 */
public abstract class AbstractAutowireCapableBeanFactory extends AbstractBeanFactory implements AutowireCapableBeanFactory {

	private InstantiationStrategy instantiationStrategy = new SimpleInstantiationStrategy();

	@Override
	protected Object createBean(String name, BeanDefinition beanDefinition) {
		Object bean = null;

		try {
			bean = instantiationStrategy.instantiation(beanDefinition);
			applyPropertyValues(name, bean, beanDefinition);
		} catch (Exception e) {
			throw new BeansException("Instantiation of [\"+ name +\"] bean failed ", e);
		}
		addSingleton(name, bean);
		return bean;
	}

	protected void applyPropertyValues(String beanName, Object bean, BeanDefinition beanDefinition) {
		PropertyValues propertyValues = beanDefinition.getPropertyValues();
		if (propertyValues == null) {
			return;
		}
		Object result = null;
		for (PropertyValue propertyValue : propertyValues.getPropertyValueList()) {
			String name = propertyValue.getName();
			Object value = propertyValue.getValue();
			try {

				if (value instanceof BeanReference) {
					BeanReference beanReference = (BeanReference) value;
					value = getBean(beanReference.getBeanName());
				}

				Class<? extends Object> valueClass = value.getClass();
				Field field = FieldUtils.getField(bean.getClass(), name, true);
				Class<?> targetType = field.getType();

				ConversionService conversionService =  getConversionService();
				if (conversionService != null) {
					if (conversionService.canConvert(valueClass, targetType)) {
						result = conversionService.convert(value, targetType);
					}
				}

				BeanUtils.setProperty(bean, name, value);
			} catch (Exception e) {
				throw new BeansException("Error setting property values for bean: " + beanName, e);
			}
		}

	}

}
