package org.springframework.context.annotation;

import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.core.env.Environment;

/**
 * @author hch
 * @date 2026/10/20
 */
public class DefaultConditionContext implements ConditionContext {

	private final Environment environment;
	private final ClassLoader classLoader;
	private final BeanDefinitionRegistry registry;

	public DefaultConditionContext(
		Environment environment,
		ClassLoader classLoader,
		BeanDefinitionRegistry registry) {

		this.environment = environment;
		this.classLoader = classLoader;
		this.registry = registry;
	}

	@Override
	public Environment getEnvironment() {
		return environment;
	}

	@Override
	public ClassLoader getClassLoader() {
		return classLoader;
	}

	@Override
	public BeanDefinitionRegistry getRegistry() {
		return registry;
	}

}
