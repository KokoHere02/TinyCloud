package org.springframework.context.annotation;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.annotation.AutowiredAnnotationBeanPostProcessor;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.support.AbstractRefreshableApplicationContext;

/**
 * @author hch
 * @date 2026/10/16
 */
public class AnnotationConfigApplicationContext extends AbstractRefreshableApplicationContext {

	private final Set<Class<?>> configurationClasses = new LinkedHashSet<>();

	/** Create an unrefreshed context for programmatic registration. */
	public AnnotationConfigApplicationContext() {
	}

	/** Register the supplied classes and refresh immediately, preserving existing usage. */
	public AnnotationConfigApplicationContext(Class<?>... configurationClasses) {
		register(configurationClasses);
		refresh();
	}

	/** Queue configuration classes to be loaded during refresh; do not create beans here. */
	public void register(Class<?>... configurationClasses) {
		Objects.requireNonNull(configurationClasses, "Configuration classes must not be null");
		for (Class<?> configurationClass : configurationClasses) {
			Objects.requireNonNull(configurationClass, "Configuration class must not be null");
		}
		for (Class<?> configurationClass : configurationClasses) {
			this.configurationClasses.add(configurationClass);
		}
	}

	@Override
	protected void loadBeanDefinitions(DefaultListableBeanFactory beanFactory) throws BeansException {
		String processorName = ClassPathBeanDefinitionScanner
			.AUTOWIRED_ANNOTATION_PROCESSOR_BEAN_NAME;
		if (!beanFactory.containsBeanDefinition(processorName)) {
			beanFactory.registerBeanDefinition(
				processorName,
				new BeanDefinition(AutowiredAnnotationBeanPostProcessor.class));
		}

		ClassLoader loader = Thread.currentThread().getContextClassLoader();
		if (loader == null) {
			loader = getClass().getClassLoader();
		}
		ConditionEvaluator evaluator = new ConditionEvaluator(
			new DefaultConditionContext(getEnvironment(), loader, beanFactory));
		for (Class<?> type : configurationClasses) {
			if (evaluator.shouldSkip(type, ConditionPhase.PARSE_CONFIGURATION)) {
				continue;
			}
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
