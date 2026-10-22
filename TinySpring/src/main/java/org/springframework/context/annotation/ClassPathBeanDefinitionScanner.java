package org.springframework.context.annotation;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Predicate;

import org.apache.commons.lang3.StringUtils;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.annotation.AutowiredAnnotationBeanPostProcessor;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;

/**
 * @author hch
 * @date 2026/9/12
 */
public class ClassPathBeanDefinitionScanner extends ClassPathScanningCandidateComponentProvider{

	public static final String AUTOWIRED_ANNOTATION_PROCESSOR_BEAN_NAME = "org.springframework.context.annotation.internalAutowiredAnnotationProcessor";

	private BeanDefinitionRegistry registry;
	private Predicate<BeanDefinition> candidateFilter = candidate -> true;

	public ClassPathBeanDefinitionScanner(BeanDefinitionRegistry registry) {
		this.registry = registry;
	}

	public ClassPathBeanDefinitionScanner(BeanDefinitionRegistry registry,
		Predicate<BeanDefinition> candidateFilter) {
		this.registry = registry;
		this.candidateFilter = candidateFilter;
	}

	public ClassPathBeanDefinitionScanner() {
	}

	public Set<String> doScan(String... basePackages) {
		Set<String> scannedNames = new LinkedHashSet<>();
		Set<String> packages = new LinkedHashSet<>();
		for (String basePackage : basePackages) {
			packages.add(basePackage.trim());
		}
		for (String basePackage : packages) {
			Set<BeanDefinition> candidates = findCandidateComponents(basePackage);
			for (BeanDefinition candidate : candidates) {
				String beanScope = resolveBeanScope(candidate);
				if (StringUtils.isNotBlank(beanScope)) {
					candidate.setScope(beanScope);
				}
				if (!candidateFilter.test(candidate)) {
					continue;
				}
				String beanName = AnnotationBeanNameGenerator.generateBeanName(candidate.getBeanClass());
				scannedNames.add(beanName);
				if (registry.containsBeanDefinition(beanName)) {
					BeanDefinition existing = registry.getBeanDefinition(beanName);
					if (existing.getFactoryMethod() == null
						&& existing.getBeanClass().equals(candidate.getBeanClass())) {
						continue;
					}
					throw new BeansException("Conflicting component name: " + beanName);
				}
				registry.registerBeanDefinition(beanName, candidate);
			}
		}

		if (!registry.containsBeanDefinition(AUTOWIRED_ANNOTATION_PROCESSOR_BEAN_NAME)) {
			registry.registerBeanDefinition(
				AUTOWIRED_ANNOTATION_PROCESSOR_BEAN_NAME,
				new BeanDefinition(AutowiredAnnotationBeanPostProcessor.class));
		}
		return scannedNames;
	}

	private String resolveBeanScope(BeanDefinition beanDefinition) {
		Class<?> beanClass = beanDefinition.getBeanClass();
		Scope scope = beanClass.getAnnotation(Scope.class);
		if (scope != null) {
			return scope.value();
		}
		return "";
	}

	public BeanDefinitionRegistry getRegistry() {
		return registry;
	}

}
