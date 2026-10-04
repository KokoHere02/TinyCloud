package org.springframework.beans.factory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.beans.factory.support.DefaultSingletonBeanRegistry;
import org.springframework.core.convert.ConversionService;
import org.springframework.utils.StringValueResolver;

/**
 * @author hch
 * @date 2026/9/9
 */
public abstract class AbstractBeanFactory extends DefaultSingletonBeanRegistry implements ConfigurableBeanFactory {

	private final List<BeanPostProcessor> beanPostProcessors = new ArrayList<>();

	private ConversionService conversionService;

	private final Map<String, Object> factoryBeanObjectCache = new HashMap<>();

	private final List<StringValueResolver> embeddedValueResolvers = new ArrayList<StringValueResolver>();
	private final ThreadLocal<Set<String>> beansInCreation =
		ThreadLocal.withInitial(LinkedHashSet::new);

	@Override
	public Object getBean(String name) throws BeansException {
		Object bean = getSingleton(name);

		if (bean != null) {
			return getObjectForBeanInstance(bean, name);
		}

		BeanDefinition beanDefinition = getBeanDefinition(name);
		Set<String> creating = beansInCreation.get();
		if (!creating.add(name)) {
			throw new BeansException(
				"Unresolvable circular dependency: "
					+ String.join(" -> ", creating)
					+ " -> " + name
			);
		}
		try {
			Object object = createBean(name, beanDefinition);
			return getObjectForBeanInstance(object, name);
		} finally {
			creating.remove(name);

			if (creating.isEmpty()) {
				beansInCreation.remove();
			}
		}
	}

	private Object getObjectForBeanInstance(Object beanInstance, String beanName) {
		Object object = beanInstance;
		try {
			if (beanInstance instanceof FactoryBean<?>) {
				FactoryBean factoryBean = (FactoryBean) object;
				if (factoryBean.isSingleton()) {
					object = this.factoryBeanObjectCache.get(beanName);
					if (object == null) {
						object = factoryBean.getObject();
						this.factoryBeanObjectCache.put(beanName, object);
					}
				} else {
					object = factoryBean.getObject();
				}
			}
		} catch (Exception e) {
			throw new BeansException("FactoryBean threw exception on object[" + beanName + "] creation", e);
		}
		return object;
	}

	@Override
	public <T> T getBean(String name, Class<T> clazz) {
		return(T) getBean(name);
	}

	public void addEmbeddedValueResolver(StringValueResolver valueResolver) {
		this.embeddedValueResolvers.add(valueResolver);
	}

	@Override
	public String resoleEmbeddedValue(String value) {
		String result = value;
		for (StringValueResolver resolver : this.embeddedValueResolvers) {
			result = resolver.resolveStringValue(result);
		}
		return result;
	}

	@Override
	public ConversionService getConversionService() {
		return conversionService;
	}

	@Override
	public void setConversionService(ConversionService conversionService) {
		this.conversionService = conversionService;
	}

	@Override
	public void addBeanPostProcessor(BeanPostProcessor beanPostProcessor) {
		this.beanPostProcessors.remove(beanPostProcessor);
		this.beanPostProcessors.add(beanPostProcessor);
	}

	protected List<BeanPostProcessor> getBeanPostProcessors() {
		return this.beanPostProcessors;
	}

	@Override
	public boolean containsBean(String name) {
		return getSingleton(name) != null || containsBeanDefinition(name);
	}

	protected abstract boolean containsBeanDefinition(String name);

	protected abstract BeanDefinition getBeanDefinition(String name);

	protected abstract Object createBean(String name, BeanDefinition beanDefinition) throws BeansException;

}
