package org.springframework.beans.factory.support;

import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.BeansException;

/**
 * @author hch
 * @date 2026/9/9
 */
public class DefaultListableBeanFactory extends AbstractAutowireCapableBeanFactory implements BeanDefinitionRegistry{

	private Map<String, BeanDefinition>  beanDefinitionMap = new HashMap<>();

	@Override
	protected BeanDefinition getBeanDefinition(String name) {
		BeanDefinition beanDefinition = beanDefinitionMap.get(name);
		if (beanDefinition == null) throw new BeansException("No bean named " + name + "is defined");
		return beanDefinition;
	}

	@Override
	public void registerBeanDefinition(String name, BeanDefinition beanDefinition) {
		beanDefinitionMap.put(name, beanDefinition);
	}

}