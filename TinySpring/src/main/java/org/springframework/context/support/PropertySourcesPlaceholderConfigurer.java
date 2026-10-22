package org.springframework.context.support;

import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.factory.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.core.env.Environment;
import org.springframework.core.env.EnvironmentPlaceholderResolver;
import org.springframework.utils.StringValueResolver;

/**
 * @author hch
 * @date 2026/10/22
 */
public class PropertySourcesPlaceholderConfigurer implements BeanFactoryPostProcessor, ApplicationContextAware {

	private Environment environment;

	@Override
	public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) throws BeansException {
		StringValueResolver resolver =
			new EnvironmentPlaceholderResolver(environment);
		for (String name : beanFactory.getBeanDefinitionsName()) {
			BeanDefinition definition = beanFactory.getBeanDefinition(name);
			for (PropertyValue propertyValue : definition.getPropertyValues().getPropertyValueList()) {
				if (propertyValue.getValue() instanceof String text) {
					propertyValue.setValue(resolver.resolveStringValue(text));
				}
			}
		}
		beanFactory.addEmbeddedValueResolver(resolver);
	}

	@Override
	public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
		this.environment = applicationContext.getEnvironment();
	}

}