package org.springframework.boot.context.properties;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;

/**
 * @author hch
 * @date 2026/10/23
 */
public class ConfigurationPropertiesRegistrar implements ImportBeanDefinitionRegistrar {

	@Override
	public void registerBeanDefinitions(
		Class<?> importingClass,
		BeanDefinitionRegistry registry
	) {
		EnableConfigurationProperties annotation = importingClass.getAnnotation(EnableConfigurationProperties.class);
		for (Class<?> clazz : annotation.value()) {
			ConfigurationProperties properties = clazz.getAnnotation(ConfigurationProperties.class);
			if (properties == null) {
				continue;
			}
			if (!registry.containsBeanDefinition(clazz.getName())) {
				BeanDefinition definition = new BeanDefinition(clazz);
				registry.registerBeanDefinition(clazz.getName(), definition);
			}

		}
		String processorName =
			ConfigurationPropertiesBindingPostProcessor.class.getName();

		if (!registry.containsBeanDefinition(processorName)) {
			registry.registerBeanDefinition(
				processorName,
				new BeanDefinition(
					ConfigurationPropertiesBindingPostProcessor.class));
		}

	}


}