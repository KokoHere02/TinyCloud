package org.springframework.context.annotation;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.support.AbstractRefreshableApplicationContext;

/**
 * @author hch
 * @date 2026/10/16
 */
public class AnnotationConfigApplicationContext extends AbstractRefreshableApplicationContext {

	private final Class<?>[] configurationClasses;

	public AnnotationConfigApplicationContext(Class<?>[] configurationClasses) {
		this.configurationClasses = configurationClasses;
		refresh();
	}

	@Override
	protected void loadBeanDefinitions(DefaultListableBeanFactory beanFactory) throws BeansException {
		for (Class<?> type : configurationClasses) {
			String name = AnnotationBeanNameGenerator.generateBeanName(type);
			if (beanFactory.containsBeanDefinition(name)) {
				BeanDefinition existing = beanFactory.getBeanDefinition(name);
				if (existing.getFactoryMethod() == null && existing.getBeanClass().equals(type)) {
					continue;
				}
				throw new BeansException("Conflicting component name: " + name);
			}
			beanFactory.registerBeanDefinition(
				name, new BeanDefinition(type));
		}
	}

}
