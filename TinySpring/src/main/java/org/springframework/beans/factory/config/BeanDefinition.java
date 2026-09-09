package org.springframework.beans.factory.config;

/**
 * @author hch
 * @date 2026/9/9
 */
public class BeanDefinition {

	private Class beanClass;

	public BeanDefinition(Class beanClass) {
		this.beanClass = beanClass;
	}

	public Class getBeanClass() {
		return beanClass;
	}
}
