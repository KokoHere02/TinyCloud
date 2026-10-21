package org.springframework.beans.factory.support;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.ClassUtils;
import org.apache.commons.lang3.reflect.TypeUtils;

import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.BeansException;
import org.springframework.utils.StringValueResolver;

/**
 * @author hch
 * @date 2026/9/9
 */
public class DefaultListableBeanFactory extends AbstractAutowireCapableBeanFactory
	implements BeanDefinitionRegistry, ConfigurableListableBeanFactory {

	private final Map<String, BeanDefinition> beanDefinitionMap = new LinkedHashMap<>();

	@Override
	public BeanDefinition getBeanDefinition(String name) {
		BeanDefinition beanDefinition = beanDefinitionMap.get(canonicalName(name));
		if (beanDefinition == null) throw new BeansException("No bean named " + name + " is defined");
		return beanDefinition;
	}

	@Override
	public void registerBeanDefinition(String name, BeanDefinition beanDefinition) {
		if (isAlias(name)) {
			throw new BeansException("Bean name is already an alias: " + name);
		}
		if (beanDefinitionMap.containsKey(name)) {
			throw new BeansException("Bean name is already registered: " + name);
		}
		beanDefinitionMap.put(name, beanDefinition);
	}

	@Override
	public boolean containsBeanDefinition(String beanName) {
		return beanDefinitionMap.containsKey(canonicalName(beanName));
	}

	@Override
	public void removeBeanDefinition(String name) {
		String canonical = canonicalName(name);
		if (getSingleton(canonical, false) != null) {
			throw new BeansException("Cannot remove definition after bean creation: " + name);
		}
		if (beanDefinitionMap.remove(canonical) == null) {
			throw new BeansException("No bean named " + name + " is defined");
		}
	}

	@Override
	public <T> Map<String, T> getBeansOfType(Class<T> type) throws BeansException {
		Map<String, T> result = new HashMap<>();
		for (String name : getBeanNamesForType(type)) {
			result.put(name, getBean(name, type));
		}
		return result;
	}

	public String[] getBeanNamesForType(Class<?> type) {
		List<String> names = new ArrayList<>();
		for (String name : getBeanDefinitionsName()) {
			if (isTypeMatch(name, type)) {
				names.add(name);
			}
		}
		return names.toArray(new String[0]);
	}

	private boolean isTypeMatch(String beanName, Class<?> requireType) {
		Class<?> beanClass = getBeanDefinition(beanName).getBeanClass();
		if (!FactoryBean.class.isAssignableFrom(beanClass)) {
			return requireType.isAssignableFrom(beanClass);
		}
		FactoryBean<?> factoryBean = getBean("&" + beanName, FactoryBean.class);
		Class<?> objectType = factoryBean.getObjectType();
		return objectType != null && requireType.isAssignableFrom(objectType);
	}

	@Override
	public <T> T getBean(Class<T> clazz) {
		ArrayList<String> beanNames = new ArrayList<>();
		for (Map.Entry<String, BeanDefinition> entry : beanDefinitionMap.entrySet()) {
			String beanName = entry.getKey();
			if (isTypeMatch(beanName, clazz)) {
				beanNames.add(beanName);
			}
		}
		if (beanNames.size() == 1) {
			return getBean(beanNames.getFirst(), clazz);
		}
		throw new BeansException(clazz + "expected single bean but found " +
			beanNames.size() + ": " + beanNames);
	}

	@Override
	public String[] getBeanDefinitionsName() {
		return beanDefinitionMap.keySet().toArray(new String[beanDefinitionMap.size()]);
	}

	@Override
	public boolean containsBeanDefinitionOfType(Class<?> type) {
		Class<?> requiredType = ClassUtils.primitiveToWrapper(type);
		for (BeanDefinition definition : beanDefinitionMap.values()) {
			Class<?> beanType = predictBeanType(definition);
			if (beanType != null && requiredType.isAssignableFrom(ClassUtils.primitiveToWrapper(beanType))) {
				return true;
			}
		}
		return false;
	}

	private Class<?> predictBeanType(BeanDefinition definition) {
		Class<?> beanClass = definition.getBeanClass();
		if (!FactoryBean.class.isAssignableFrom(beanClass)) {
			return beanClass;
		}
		if (definition.getFactoryBeanObjectType() != null) {
			return definition.getFactoryBeanObjectType();
		}
		Type factoryType = definition.getFactoryMethod() != null
			? definition.getFactoryMethod().getGenericReturnType() : beanClass;
		Map<TypeVariable<?>, Type> arguments = TypeUtils.getTypeArguments(factoryType, FactoryBean.class);
		if (arguments == null) {
			return null;
		}
		Type productType = TypeUtils.unrollVariables(arguments, FactoryBean.class.getTypeParameters()[0]);
		if (productType instanceof Class<?> productClass) {
			return productClass;
		}
		if (productType instanceof ParameterizedType parameterized && parameterized.getRawType() instanceof Class<?> rawType) {
			return rawType;
		}
		return null;
	}

	@Override
	public void preInstantiateSingletons() throws BeansException {
		beanDefinitionMap.forEach((key, value) -> {
			if (value.isSingleton() && !value.isLazyInit()) {
				getBean(key);
			}
		});
	}

}
