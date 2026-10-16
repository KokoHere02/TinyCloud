package org.springframework.beans.factory.support;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;

import org.apache.commons.beanutils.BeanUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.reflect.FieldUtils;

import org.springframework.beans.PropertyValue;
import org.springframework.beans.PropertyValues;
import org.springframework.beans.factory.AutowireCapableBeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.AbstractBeanFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.config.BeanReference;
import org.springframework.beans.factory.config.InstantiationAwareBeanPostProcessor;
import org.springframework.core.convert.ConversionService;

/**
 * @author hch
 * @date 2026/9/9
 */
public abstract class AbstractAutowireCapableBeanFactory
	extends AbstractBeanFactory
	implements AutowireCapableBeanFactory {

	private InstantiationStrategy instantiationStrategy = new SimpleInstantiationStrategy();


	@Override
	protected Object createBean(String name, BeanDefinition beanDefinition) {
		Object bean = resolveBeforeInstantiation(name, beanDefinition);;
		if (bean != null) {
			return bean;
		}

		bean = doCreateBean(name, beanDefinition);
		return bean;
	}

	private Object doCreateBean(String name, BeanDefinition beanDefinition) {
		Object bean;
		try {
			if (beanDefinition.getFactoryMethod() != null) {
				Method method = beanDefinition.getFactoryMethod();
				Object configurationBean = java.lang.reflect.Modifier.isStatic(method.getModifiers())
					? null : getBean(beanDefinition.getFactoryBeanName());
				Object[] arguments = new Object[method.getParameterCount()];
				Parameter[] parameters = method.getParameters();
				for (int i = 0; i < parameters.length; i++) {
					Qualifier qualifier = parameters[i].getAnnotation(Qualifier.class);
					arguments[i] = qualifier == null ? getBean(parameters[i].getType())
						: getBean(qualifier.value(), parameters[i].getType());
				}
				if (!method.trySetAccessible()) {
					throw new BeansException("Cannot access @Bean method: " + method);
				}
				bean = method.invoke(configurationBean, arguments);
				if (bean == null) {
					throw new BeansException("@Bean method returned null: " + method);
				}
			} else {
				bean = createBeanInstance(beanDefinition, name);
			}

			if (beanDefinition.isSingleton()) {
				Object finalBean = bean;
				addSingletonFactory(name, new ObjectFactory<Object>() {
					@Override
					public Object getObject() throws BeansException {
						return getEarlyBeanReference(name, beanDefinition, finalBean);
					}
				});
			}

			boolean continueWithPropertyPopulation = applyBeanPostProcessorsAfterInstantiation(bean, name);
			if (!continueWithPropertyPopulation) {
				return bean;
			}
			applyBeanPostProcessorsBeforeApplyingPropertyValues(name, bean, beanDefinition);
			applyPropertyValues(name, bean, beanDefinition);
			bean = initializeBean(name, bean, beanDefinition);
		} catch (Exception e) {
			if (beanDefinition.isSingleton()) {
				removeSingleton(name);
			}
			throw new BeansException("Instantiation of ["+ name +"] bean failed ", e);
		}
		registryDisposableBeanIfNecessary(name, bean, beanDefinition);

		Object exposedObject = bean;
		if (beanDefinition.isSingleton()) {
			Object earlySingletonReference = getSingleton(name, false);
			if (earlySingletonReference != null) {
				exposedObject = earlySingletonReference;
			}
			addSingleton(name, exposedObject);
		}
		return exposedObject;
	}
	protected void applyBeanPostProcessorsBeforeApplyingPropertyValues(
		String beanName,
		Object bean,
		BeanDefinition beanDefinition
	) {
		for (BeanPostProcessor beanPostProcessor : getBeanPostProcessors()) {
			if (beanPostProcessor instanceof InstantiationAwareBeanPostProcessor) {
				PropertyValues propertyValues = ((InstantiationAwareBeanPostProcessor) beanPostProcessor).
					postProcessPropertyValues(
						beanDefinition.getPropertyValues(),
						bean,
						beanName
					);
				setPropertyvalues(beanDefinition, propertyValues);
			}
		}
	}

	private static void setPropertyvalues(BeanDefinition beanDefinition, PropertyValues propertyValues) {
		if (propertyValues != null) {
			for (PropertyValue propertyValue : propertyValues.getPropertyValueList()) {
				beanDefinition.getPropertyValues().addPropertyValue(propertyValue);
			}
		}
	}

	private boolean applyBeanPostProcessorsAfterInstantiation(Object bean, String beanName) {
		for (BeanPostProcessor beanPostProcessor : getBeanPostProcessors()) {
			if (beanPostProcessor instanceof InstantiationAwareBeanPostProcessor) {
				boolean continueWithPropertyPopulation = ((InstantiationAwareBeanPostProcessor) beanPostProcessor).postProcessAfterInstantiation(bean, beanName);
				if (!continueWithPropertyPopulation) {
					return false;
				}
			}
		}
		return true;
	}

	private Object createBeanInstance(BeanDefinition beanDefinition, String name) {

		Constructor<?> selected = null;

		for (BeanPostProcessor processor : getBeanPostProcessors()) {
			if (processor instanceof InstantiationAwareBeanPostProcessor aware) {
				Constructor<?>[] candidates =
					aware.determineCandidateConstructors(beanDefinition.getBeanClass(), name);

				if (candidates != null && candidates.length > 0) {
					selected = candidates[0];
					break;
				}
			}
		}
		if (selected == null) {
			return instantiationStrategy.instantiation(beanDefinition);
		}

		Parameter[] parameters = selected.getParameters();
		Object[] arguments = new Object[parameters.length];
		for (int i = 0; i < parameters.length; i++) {
			Parameter parameter = parameters[i];

			Qualifier qualifier = parameter.getAnnotation(Qualifier.class);

			arguments[i] = qualifier != null
				? getBean(qualifier.value(), parameter.getType())
				: getBean(parameter.getType());
		}

		return instantiationStrategy.instantiation(
			beanDefinition,
			selected,
			arguments
		);
	}

	protected Object resolveBeforeInstantiation(String beanName, BeanDefinition beanDefinition) {
		Object bean = applyBeanPostProcessorsBeforeInstantiation(beanDefinition.getBeanClass(), beanName);
		if (bean != null) {
			bean = applyBeanPostProcessorsAfterInitialization(bean, beanName);
		}
		return bean;
	}

	protected Object applyBeanPostProcessorsBeforeInstantiation(Class<?> clazz, String beanName) {
		for (BeanPostProcessor beanPostProcessor : getBeanPostProcessors()) {
			if (beanPostProcessor instanceof InstantiationAwareBeanPostProcessor) {
				Object bean = ((InstantiationAwareBeanPostProcessor) beanPostProcessor).postProcessBeforeInstantiation(clazz, beanName);
				if (bean != null) {
					return bean;
				}
			}
		}
		return null;
	}

	@Override
	public Object applyBeanPostProcessorsAfterInitialization(Object bean, String beanName) {
		for (BeanPostProcessor beanPostProcessor : getBeanPostProcessors()) {
			Object object = beanPostProcessor.postProcessAfterInitialization(bean, beanName);
			if (object == null) {
				return bean;
			}
			bean = object;
		}
		return bean;
	}

	@Override
	public Object applyBeanPostProcessorsBeforeInitialization(Object bean, String beanName) {
		for (BeanPostProcessor beanPostProcessor : getBeanPostProcessors()) {
			Object object = beanPostProcessor.postProcessBeforeInitialization(bean, beanName);
			if (object == null) {
				return bean;
			}
			bean = object;
		}
		return bean;
	}

	protected void applyPropertyValues(String beanName, Object bean, BeanDefinition beanDefinition) {
		PropertyValues propertyValues = beanDefinition.getPropertyValues();
		if (propertyValues == null) {
			return;
		}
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
						value = conversionService.convert(value, targetType);
					}
				}

				BeanUtils.setProperty(bean, name, value);
			} catch (Exception e) {
				throw new BeansException("Error setting property values for bean: " + beanName, e);
			}
		}
	}

	protected Object getEarlyBeanReference(String beanName, BeanDefinition beanDefinition, Object bean) {
		Object exposedObject = bean;
		for (BeanPostProcessor bp : getBeanPostProcessors()) {
			if (bp instanceof InstantiationAwareBeanPostProcessor) {
				exposedObject = ((InstantiationAwareBeanPostProcessor) bp).getEarlyBeanReference(exposedObject, beanName);
				if (exposedObject == null) {
					return exposedObject;
				}
			}
		}

		return exposedObject;
	}

	protected void registryDisposableBeanIfNecessary(String name, Object bean, BeanDefinition beanDefinition) {
		if (beanDefinition.isSingleton()) {
			if (bean instanceof DisposableBean || StringUtils.isNotBlank(beanDefinition.getDestroyMethodName())) {
				registerDisposableBean(name, new DisposableBeanAdapter(bean, name, beanDefinition.getDestroyMethodName()));
			}
		}
	}

	protected Object initializeBean(String beanName, Object bean, BeanDefinition beanDefinition) {
		if (bean instanceof BeanFactoryAware) {
			((BeanFactoryAware) bean).setBeanFactory(this);
		}

		Object wrappedBean = applyBeanPostProcessorsBeforeInitialization(bean, beanName);

		try {
			invokeInitMethods(beanName, wrappedBean, beanDefinition);
		} catch (Throwable ex) {
			throw new BeansException("Invocation of init method of bean[" + beanName + "] failed", ex);
		}
		wrappedBean = applyBeanPostProcessorsAfterInitialization(wrappedBean, beanName);
		return wrappedBean;
	}

	protected void invokeInitMethods(String name, Object bean, BeanDefinition beanDefinition) throws Exception {
		if (bean instanceof InitializingBean) {
			((InitializingBean) bean).afterPropertiesSet();
		}

		String initMethodName = beanDefinition.getInitMethodName();
		if (StringUtils.isNotBlank(initMethodName) && !(bean instanceof InitializingBean && "afterPropertiesSet".equals(initMethodName))) {
			Method initMethod = beanDefinition.getBeanClass().getMethod(initMethodName);
			if (initMethod == null) {
				throw new BeansException("Could not find an init method named '" + initMethodName + "' on bean with name '" + name + "'");
			}
			initMethod.invoke(bean);
		}

	}

}
