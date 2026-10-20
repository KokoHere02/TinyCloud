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
	private final Map<String, String> aliases = new HashMap<>();

	@Override
	public void destroySingletons() {
		try {
			super.destroySingletons();
		} finally {
			factoryBeanObjectCache.clear();
		}
	}

	public void registerAlias(String beanName, String alias) {
		if (beanName == null || beanName.isBlank() || alias == null || alias.isBlank()
			|| beanName.startsWith("&") || alias.startsWith("&")) {
			throw new BeansException("Invalid bean name or alias");
		}
		String canonical = canonicalName(beanName);
		if (alias.equals(canonical) || isAlias(alias) || containsBean(alias)) {
			throw new BeansException("Bean name already in use: " + alias);
		}
		aliases.put(alias, canonical);
	}

	protected String canonicalName(String name) {
		while (aliases.containsKey(name)) {
			name = aliases.get(name);
		}
		return name;
	}

	protected boolean isAlias(String name) {
		return aliases.containsKey(name);
	}

	private final List<StringValueResolver> embeddedValueResolvers = new ArrayList<StringValueResolver>();
	private final ThreadLocal<Set<String>> beansInCreation =
		ThreadLocal.withInitial(LinkedHashSet::new);

	@Override
	public Object getBean(String name) throws BeansException {
		if (name == null || name.isEmpty()) {
			throw new BeansException("Bean name must not be empty");
		}

		boolean factoryReference = name.startsWith("&");
		String beanName = canonicalName(factoryReference ? name.substring(1) : name);
		if (beanName.isEmpty()) {
			throw new BeansException("Bean name must not be empty");
		}
		Object bean = getSingleton(beanName);

		if (bean != null) {
			return getObjectForBeanInstance(bean, beanName, factoryReference);
		}

		BeanDefinition beanDefinition = getBeanDefinition(beanName);
		Set<String> creating = beansInCreation.get();
		if (!creating.add(beanName)) {
			throw new BeansException(
				"Unresolvable circular dependency: "
					+ String.join(" -> ", creating)
					+ " -> " + beanName
			);
		}
		try {
			Object object = createBean(beanName, beanDefinition);
			return getObjectForBeanInstance(object, beanName, factoryReference);
		} finally {
			creating.remove(beanName);

			if (creating.isEmpty()) {
				beansInCreation.remove();
			}
		}
	}

	public boolean isCurrentlyInCreation(String name) {
		return beansInCreation.get().contains(canonicalName(name));
	}

	private Object getObjectForBeanInstance(
		Object beanInstance,
		String beanName,
		boolean factoryReference
	) {
		if (factoryReference) {
			if (!(beanInstance instanceof FactoryBean<?>)) {
				throw new BeansException(
					"Bean '" + beanName + "' is not a FactoryBean"
				);
			}
			return beanInstance;
		}

		if (!(beanInstance instanceof FactoryBean<?> factoryBean)) {
			return beanInstance;
		}
		try {
				if (!factoryBean.isSingleton()) {
					return factoryBean.getObject();
				}
				Object object = this.factoryBeanObjectCache.get(beanName);
				if (object == null) {
					object = factoryBean.getObject();
					this.factoryBeanObjectCache.put(beanName, object);
				}
				return object;
		} catch (Exception e) {
			throw new BeansException("FactoryBean threw exception on object[" + beanName + "] creation", e);
		}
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
		if (name == null || name.isEmpty()) {
			return false;
		}
		boolean factoryReference = name.startsWith("&");
		String beanName = canonicalName(factoryReference ? name.substring(1) : name);
		if (beanName.isEmpty()) {
			return false;
		}
		Object singleton = getSingleton(beanName, false);
		if (singleton != null) {
			return !factoryReference || singleton instanceof FactoryBean<?>;
		}
		if (!containsBeanDefinition(beanName)) {
			return false;
		}
		return !factoryReference
			|| FactoryBean.class.isAssignableFrom(
			getBeanDefinition(beanName).getBeanClass()
		);
	}

	protected abstract boolean containsBeanDefinition(String name);

	protected abstract BeanDefinition getBeanDefinition(String name);

	protected abstract Object createBean(String name, BeanDefinition beanDefinition) throws BeansException;

}
