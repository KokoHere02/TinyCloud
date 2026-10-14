package org.springframework.context.annotation;

import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;

/**
 * @author hch
 * @date 2026/10/14
 */
public class ConfigurationClassParser {

	public void process(
		Class<?> configurationClass,
		BeanDefinitionRegistry registry
	) {
		for (Class<?> importedClass : getImports(configurationClass)) {
			if (ImportBeanDefinitionRegistrar.class.isAssignableFrom(importedClass)) {
				ImportBeanDefinitionRegistrar registrar = createRegistrar(importedClass);
				registrar.registerBeanDefinitions(configurationClass, registry);
				continue;
			}
			registry.registerBeanDefinition(importedClass.getName(), new BeanDefinition(importedClass));
		}
	}

	private ImportBeanDefinitionRegistrar createRegistrar(Class<?> importedClass) {
		try {
			return importedClass.asSubclass(ImportBeanDefinitionRegistrar.class)
				.getDeclaredConstructor().newInstance();
		} catch (ReflectiveOperationException error) {
			Throwable cause = error instanceof InvocationTargetException
				? error.getCause() : error;
			throw new BeansException("Could not instantiate import registrar "
				+ importedClass.getName(), cause);
		}
	}

	private Set<Class<?>> getImports(Class<?> configurationClass) {
		Set<Class<?>> imports = new LinkedHashSet<>();
		Set<Class<?>> visited = new HashSet<>();
		collectImports(configurationClass, imports, visited);
		return imports;
	}

	private void collectImports(
		Class<?> currentType,
		Set<Class<?>> imports,
		Set<Class<?>> visited) {

		if (!visited.add(currentType)) {
			return;
		}

		Import importAnnotation = currentType.getDeclaredAnnotation(Import.class);
		if (importAnnotation != null) {
			Collections.addAll(imports, importAnnotation.value());
		}

		for (Annotation annotation : currentType.getDeclaredAnnotations()) {
			Class<? extends Annotation> annotationType = annotation.annotationType();

			// @Import 已处理；跳过 @Retention、@Target 等基础元注解
			if (annotationType == Import.class
				|| annotationType.getName().startsWith("java.lang.annotation.")) {
				continue;
			}

			collectImports(annotationType, imports, visited);
		}
	}

}
