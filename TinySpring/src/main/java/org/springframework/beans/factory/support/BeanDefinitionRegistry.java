package org.springframework.beans.factory.support;

import org.springframework.beans.BeanDefinition;

/**
 * @author hch
 * @date 2026/9/9
 */
public interface BeanDefinitionRegistry {

	void registerBeanDefinition(String name, BeanDefinition beanDefinition);

}
