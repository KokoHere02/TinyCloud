package org.springframework.beans.factory;

import java.io.IOException;
import java.util.Properties;

import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.PropertyValues;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.utils.StringValueResolver;

/**
 * @author hch
 * @date 2026/9/13
 */
public class PropertyPlaceholderConfigurer implements BeanFactoryPostProcessor {

	public static final String PLACEHOLDER_PREFIX = "${";

	public static final String PLACEHOLDER_SUFFIX = "}";

	private String location;

	public PropertyPlaceholderConfigurer() {
	}

	public PropertyPlaceholderConfigurer(String location) {
		this.location = location;
	}

	@Override
	public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) throws BeansException {
		Properties properties = localProperties();

		processProperties(beanFactory, properties);

		StringValueResolver valueResolver = new PlaceholderResolvingStringValueResolver(properties);
		beanFactory.addEmbeddedValueResolver(valueResolver);
	}

	private Properties localProperties() {
		try {
			DefaultResourceLoader resourceLoader = new DefaultResourceLoader();
			Resource resource = resourceLoader.getResource(location);
			Properties properties = new Properties();
			properties.load(resource.getInputStream());
			return properties;
		} catch (IOException e) {
			throw new BeansException("load properties Exception :", e);
		}
	}

	private void processProperties(ConfigurableListableBeanFactory beanFactory, Properties properties) {
		String[] beanNames = beanFactory.getBeanDefinitionsName();
		for (String beanName : beanNames) {
			BeanDefinition beanDefinition = beanFactory.getBeanDefinition(beanName);
			resolvePropertiesValues(beanDefinition, properties);
		}

	}

	private void resolvePropertiesValues(BeanDefinition beanDefinition, Properties properties) {
		PropertyValues propertyValues = beanDefinition.getPropertyValues();
		for (PropertyValue propertyValue : propertyValues.getPropertyValueList()) {
			Object value = propertyValue.getValue();
			if (value instanceof String) {
				String resolved = resolvePlaceholder((String) value, properties);
				propertyValues.addPropertyValue(new PropertyValue(propertyValue.getName(), resolved));
			}
		}

	}

	private String resolvePlaceholder(String value, Properties properties) {
		StringBuffer buf = new StringBuffer(value);
		int startIndex = value.indexOf(PLACEHOLDER_PREFIX);
		int endIndex = value.indexOf(PLACEHOLDER_SUFFIX);
		if (startIndex != -1 && endIndex != -1 && startIndex < endIndex) {
			String valKey = value.substring(startIndex + 2, endIndex);
			String val = properties.getProperty(valKey);
			buf.replace(startIndex, endIndex + 1, val);
		}
		return buf.toString();
	}

	public void setLocation(String location) {
		this.location = location;
	}

	private class PlaceholderResolvingStringValueResolver implements StringValueResolver {

		private Properties properties;

		public PlaceholderResolvingStringValueResolver(Properties properties) {
			this.properties = properties;
		}

		public PlaceholderResolvingStringValueResolver() {
		}

		@Override
		public String resolveStringValue(String strVal) {
			return PropertyPlaceholderConfigurer.this.resolvePlaceholder(strVal, properties);
		}

	}

}