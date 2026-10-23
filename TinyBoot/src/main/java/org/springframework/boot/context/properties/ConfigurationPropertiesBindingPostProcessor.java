package org.springframework.boot.context.properties;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;

/**
 * @author hch
 * @date 2026/10/23
 */
public class ConfigurationPropertiesBindingPostProcessor
	implements BeanPostProcessor, ApplicationContextAware {

	private Binder binder;

	@Override
	public Object postProcessBeforeInitialization(Object bean, String beanName) {
		ConfigurationProperties annotation =
			bean.getClass().getAnnotation(ConfigurationProperties.class);

		if (annotation != null) {
			binder.bind(annotation.prefix(), bean);
		}
		return bean;
	}

	@Override
	public Object postProcessAfterInitialization(Object bean, String beanName) {
		return bean;
	}

	@Override
	public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
		this.binder = new Binder(applicationContext.getEnvironment());
	}

}