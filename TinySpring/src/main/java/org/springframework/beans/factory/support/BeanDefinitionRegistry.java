package org.springframework.beans.factory.support;

import org.springframework.beans.factory.config.BeanDefinition;

/**
 * @author hch
 * @date 2026/9/9
 */
public interface BeanDefinitionRegistry {

	void registerBeanDefinition(String name, BeanDefinition beanDefinition);

	/** Remove definition metadata before bean creation (for example, a rejected configuration). */
	void removeBeanDefinition(String name);

	boolean containsBeanDefinition(String beanName);

	BeanDefinition getBeanDefinition(String beanName);

	void registerAlias(String beanName, String alias);

	boolean containsBeanDefinitionOfType(Class<?> type);

}
