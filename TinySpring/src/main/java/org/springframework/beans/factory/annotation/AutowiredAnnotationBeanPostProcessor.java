package org.springframework.beans.factory.annotation;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import org.apache.commons.beanutils.BeanUtils;

import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValues;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.config.InstantiationAwareBeanPostProcessor;
import org.springframework.core.convert.ConversionService;

/**
 * @author hch
 * @date 2026/9/21
 */
public class AutowiredAnnotationBeanPostProcessor implements InstantiationAwareBeanPostProcessor, BeanFactoryAware {

	private ConfigurableListableBeanFactory beanFactory;

	@Override
	public void setBeanFactory(BeanFactory beanFactory) throws BeansException {
		this.beanFactory = (ConfigurableListableBeanFactory) beanFactory;
	}

	@Override
	public PropertyValues postProcessPropertyValues(PropertyValues pvs, Object bean, String beanName) {
		Class<?> clazz = bean.getClass();
		Field[] fields = clazz.getDeclaredFields();
		for (Field field : fields) {
			Value valueAnnotation = field.getAnnotation(Value.class);
			if (valueAnnotation != null) {
				Object value = valueAnnotation.value();
				value = beanFactory.resoleEmbeddedValue((String) value);

				Class<? extends Object> sourceClass = value.getClass();
				Class<?> targetType = field.getType();
				ConversionService conversionService = beanFactory.getConversionService();
				if (conversionService != null) {
					if (conversionService.canConvert(sourceClass, targetType)) {
						value = conversionService.convert(value, targetType);
					}
				}
				try {
					field.setAccessible(true);
					field.set(bean, value);
				} catch (IllegalAccessException | IllegalArgumentException e) {
					throw new BeansException(
						"Failed to inject @Value field: "
							+ beanName + "." + field.getName(),
						e);
				}
			}
		}

		for (Field field : fields) {
			Autowired autowiredAnnotation = field.getAnnotation(Autowired.class);
			if (autowiredAnnotation != null) {
				Class<?> fieldType = field.getType();
				String dependentBeanName = null;
				Object dependentBean = null;
				Qualifier qualifierAnnotation = field.getAnnotation(Qualifier.class);
				if (qualifierAnnotation != null) {
					dependentBeanName = qualifierAnnotation.value();
					dependentBean = beanFactory.getBean(dependentBeanName, fieldType);
				} else {
					dependentBean = beanFactory.getBean(fieldType);
				}
				try {
					field.setAccessible(true);
					field.set(bean, dependentBean);
				} catch (Exception e) {
					throw new BeansException("BeanUtils copy Exception", e);
				}
			}
		}

		return pvs;
	}

	@Override
	public Constructor<?>[] determineCandidateConstructors(Class<?> beanClass, String beanName) throws BeansException {
		Constructor<?>[] constructors = beanClass.getDeclaredConstructors();
		Constructor<?> selected = null;
		for (Constructor<?> constructor : constructors) {
			if (!constructor.isAnnotationPresent(Autowired.class)) {
				continue;
			}
			if (selected != null) {
				throw new BeansException(
					"Multiple @Autowired constructors: " + beanName
				);
			}

			selected = constructor;
		}
		if (selected != null) {
			return new Constructor<?>[]{selected};
		}
		if (constructors.length == 1) {
			return constructors;
		}
		return null;
	}

	@Override
	public Object postProcessBeforeInstantiation(Class<?> beanClass, String beanName) throws BeansException {
		return null;
	}

	@Override
	public boolean postProcessAfterInstantiation(Object bean, String beanName) throws BeansException {
		return true;
	}

	@Override
	public Object postProcessBeforeInitialization(Object bean, String beanName) {
		return bean;
	}

	@Override
	public Object postProcessAfterInitialization(Object bean, String beanName) {
		return bean;
	}

}