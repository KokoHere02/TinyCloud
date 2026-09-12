package org.springframework.beans.factory.support;

import org.springframework.beans.BeansException;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.ResourceLoader;

/**
 * @author hch
 * @date 2026/9/12
 */
public abstract class AbstractBeanDefinitionReader implements BeanDefinitionReader {

	private ResourceLoader resourceLoader;

	private BeanDefinitionRegistry beanDefinitionRegistry;

	public AbstractBeanDefinitionReader(ResourceLoader resourceLoader, BeanDefinitionRegistry beanDefinitionRegistry) {
		this.resourceLoader = resourceLoader;
		this.beanDefinitionRegistry = beanDefinitionRegistry;
	}

	public AbstractBeanDefinitionReader() {
	}

	protected AbstractBeanDefinitionReader(BeanDefinitionRegistry registry) {
		this(new DefaultResourceLoader(), registry);
	}

	@Override
	public ResourceLoader getResourceLoader() {
		return resourceLoader;
	}

	@Override
	public BeanDefinitionRegistry getRegistry() {
		return beanDefinitionRegistry;
	}

	public void setResourceLoader(ResourceLoader resourceLoader) {
		this.resourceLoader = resourceLoader;
	}

	@Override
	public void loadBeanDefinitions(String[] locations) throws BeansException {
		for (String location : locations) {
			loadBeanDefinitions(location);
		}
	}

}