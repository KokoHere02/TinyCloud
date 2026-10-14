package org.springframework.context.annotation;

import org.springframework.beans.factory.support.BeanDefinitionRegistry;

/**
 * @author hch
 * @date 2026/10/14
 */
public interface ImportBeanDefinitionRegistrar {

	void registerBeanDefinitions(Class<?> importingClass, BeanDefinitionRegistry registry);

}
