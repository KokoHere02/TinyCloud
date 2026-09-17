package org.springframework.beans.factory.support;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.BeansException;
import org.springframework.utils.StringValueResolver;

/**
 * @author hch
 * @date 2026/9/9
 */
public class DefaultListableBeanFactory extends AbstractAutowireCapableBeanFactory
	implements BeanDefinitionRegistry, ConfigurableListableBeanFactory {

	private Map<String, BeanDefinition>  beanDefinitionMap = new HashMap<>();

	private final List<StringValueResolver> embeddedValueResolvers = new ArrayList<StringValueResolver>();

	@Override
	public BeanDefinition getBeanDefinition(String name) {
		BeanDefinition beanDefinition = beanDefinitionMap.get(name);
		if (beanDefinition == null) throw new BeansException("No bean named " + name + " is defined");
		return beanDefinition;
	}

	@Override
	public void registerBeanDefinition(String name, BeanDefinition beanDefinition) {
		beanDefinitionMap.put(name, beanDefinition);
	}

	@Override
	public boolean containsBeanDefinition(String beanName) {
		return beanDefinitionMap.containsKey(beanName);
	}

	@Override
	public <T> Map<String, T> getBeansOfType(Class<T> type) throws BeansException {
		Map<String, T> result = new HashMap<>();
		beanDefinitionMap.forEach((name, beanDefinition) -> {
			Class beanClass = beanDefinition.getBeanClass();
			if (type.isAssignableFrom(beanClass)) {
				T bean = (T) getBean(name);
				result.put(name, bean);
			}
		});
		return result;
	}

	@Override
	public <T> T getBean(Class<T> clazz) {
		ArrayList<String> beanNames = new ArrayList<>();
		for (Map.Entry<String, BeanDefinition> entry : beanDefinitionMap.entrySet()) {
			BeanDefinition beanDefinition = entry.getValue();
			if (clazz.isAssignableFrom(beanDefinition.getBeanClass())) {
				beanNames.add(entry.getKey());
			}
		}
		if (beanNames.size() == 1) {
			return getBean(beanNames.get(0), clazz);
		}
		throw new BeansException(clazz + "expected single bean but found " +
			beanNames.size() + ": " + beanNames);
	}

	@Override
	public String[] getBeanDefinitionsName() {
		return beanDefinitionMap.keySet().toArray(new String[beanDefinitionMap.size()]);
	}

	@Override
	public void addEmbeddedValueResolver(StringValueResolver stringValueResolver) {
		this.embeddedValueResolvers.add(stringValueResolver);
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