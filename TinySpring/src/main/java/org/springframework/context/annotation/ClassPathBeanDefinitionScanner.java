package org.springframework.context.annotation;

import java.util.Set;

import org.apache.commons.lang3.StringUtils;

import org.springframework.beans.factory.annotation.AutowiredAnnotationBeanPostProcessor;
import org.springframework.stereotype.Controller;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.ControllerAdvice;

/**
 * @author hch
 * @date 2026/9/12
 */
public class ClassPathBeanDefinitionScanner extends ClassPathScanningCandidateComponentProvider{

	public static final String AUTOWIRED_ANNOTATION_PROCESSOR_BEAN_NAME = "org.springframework.context.annotation.internalAutowiredAnnotationProcessor";

	private BeanDefinitionRegistry registry;

	public ClassPathBeanDefinitionScanner(BeanDefinitionRegistry registry) {
		this.registry = registry;
	}

	public ClassPathBeanDefinitionScanner() {
	}

	public void doScan(String... basePackages) {
		for (String basePackage : basePackages) {
			Set<BeanDefinition> candidates = findCandidateComponents(basePackage);
			for (BeanDefinition candidate : candidates) {
				String beanScope = resolveBeanScope(candidate);
				if (StringUtils.isNotBlank(beanScope)) {
					candidate.setScope(beanScope);
				}
				String beanName = determineBeanName(candidate);
				registry.registerBeanDefinition(beanName, candidate);
			}
		}

		registry.registerBeanDefinition(AUTOWIRED_ANNOTATION_PROCESSOR_BEAN_NAME, new BeanDefinition(AutowiredAnnotationBeanPostProcessor.class));
	}

	private String resolveBeanScope(BeanDefinition beanDefinition) {
		Class<?> beanClass = beanDefinition.getBeanClass();
		Scope scope = beanClass.getAnnotation(Scope.class);
		if (scope != null) {
			return scope.value();
		}
		return "";
	}

	private String determineBeanName(BeanDefinition beanDefinition) {
		Class<?> type = beanDefinition.getBeanClass();
		ControllerAdvice advice =
			type.getAnnotation(ControllerAdvice.class);

		if (advice != null && StringUtils.isNotBlank(advice.value())) {
			return advice.value();
		}

		Controller controller = type.getAnnotation(Controller.class);
		if (controller != null
			&& StringUtils.isNotBlank(controller.value())) {
			return controller.value();
		}

		Component component = type.getAnnotation(Component.class);
		if (component != null
			&& StringUtils.isNotBlank(component.value())) {
			return component.value();
		}

		Configuration configuration = type.getAnnotation(Configuration.class);
		if (configuration != null
			&& StringUtils.isNotBlank(configuration.value())) {
			return configuration.value();
		}

		return StringUtils.uncapitalize(type.getSimpleName());
	}

	public BeanDefinitionRegistry getRegistry() {
		return registry;
	}

}
