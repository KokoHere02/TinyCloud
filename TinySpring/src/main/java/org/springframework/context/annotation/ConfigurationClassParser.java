package org.springframework.context.annotation;

import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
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

	private final Set<Class<?>> processedClasses = new HashSet<>();

	public void process(Class<?> configurationClass, BeanDefinitionRegistry registry) {
		process(AnnotationBeanNameGenerator.generateBeanName(configurationClass), configurationClass, registry);
	}

	public void process(
		String configurationBeanName,
		Class<?> configurationClass,
		BeanDefinitionRegistry registry
	) {
		if (!processedClasses.add(configurationClass)) {
			return;
		}
		ComponentScan componentScan = configurationClass.getAnnotation(ComponentScan.class);
		if (componentScan != null) {
			ClassPathBeanDefinitionScanner scanner =
				new ClassPathBeanDefinitionScanner(registry);
			String[] paths = componentScan.value();
			if (paths.length == 0) {
				paths = new String[]{configurationClass.getPackageName()};
			}
			Set<String> scannedNames = scanner.doScan(paths);
			for (String name : scannedNames) {
				Class<?> type = registry.getBeanDefinition(name).getBeanClass();
				process(name, type, registry);
			}
		}
		for (Method method : getCandidateMethods(configurationClass)) {
			Bean bean = method.getAnnotation(Bean.class);

			if (bean != null) {
				if (method.getReturnType() == void.class
					|| java.lang.reflect.Modifier.isAbstract(method.getModifiers())) {
					throw new BeansException("Invalid @Bean method: " + method);
				}
				BeanDefinition beanDefinition = new BeanDefinition(method.getReturnType());
				String[] names = bean.value();
				if (names.length == 0) {
					names = new String[]{method.getName()};
				}
				Set<String> uniqueNames = new LinkedHashSet<>();
				for (String name : names) {
					if (name == null || name.isBlank() || name.startsWith("&")) {
						throw new BeansException("Invalid @Bean name on method: " + method);
					}
					if (registry.containsBeanDefinition(name) || name.equals(configurationBeanName)) {
						throw new BeansException("@Bean name already in use: " + name + " on " + method);
					}
					uniqueNames.add(name);
				}
				String beanName = names[0];
				beanDefinition.setFactoryBeanName(configurationBeanName);
				beanDefinition.setFactoryMethod(method);
				registry.registerBeanDefinition(beanName, beanDefinition);
				for (String alias : uniqueNames) {
					if (!alias.equals(beanName)) {
						registry.registerAlias(beanName, alias);
					}
				}
			}
		}
		for (Class<?> importedClass : getImports(configurationClass)) {
			if (ImportBeanDefinitionRegistrar.class.isAssignableFrom(importedClass)) {
				ImportBeanDefinitionRegistrar registrar = createRegistrar(importedClass);
				registrar.registerBeanDefinitions(configurationClass, registry);
				continue;
			}
			if (processedClasses.contains(importedClass)) {
				continue;
			}
			String beanName = AnnotationBeanNameGenerator.generateBeanName(importedClass);
			if (registry.containsBeanDefinition(beanName)) {
				BeanDefinition existing = registry.getBeanDefinition(beanName);
				if (existing.getFactoryMethod() != null || !existing.getBeanClass().equals(importedClass)) {
					throw new BeansException("Conflicting imported bean name: " + beanName);
				}
			} else {
				registry.registerBeanDefinition(
					beanName, new BeanDefinition(importedClass));
			}
			process(beanName, importedClass, registry);
		}
	}

	private Set<Method> getCandidateMethods(Class<?> type) {
		Set<Method> methods = new LinkedHashSet<>();
		Set<String> signatures = new HashSet<>();
		for (Class<?> current = type; current != null && current != Object.class;
			current = current.getSuperclass()) {
			for (Method method : current.getDeclaredMethods()) {
				if (method.isBridge() || method.isSynthetic()) {
					continue;
				}
				String signature = method.getName() + java.util.Arrays.toString(method.getParameterTypes());
				if (signatures.add(signature)) {
					methods.add(method);
				}
			}
		}
		// Include inherited public interface methods as well.
		for (Method method : type.getMethods()) {
			String signature = method.getName() + java.util.Arrays.toString(method.getParameterTypes());
			if (!method.isBridge() && !method.isSynthetic() && signatures.add(signature)) {
				methods.add(method);
			}
		}
		return methods;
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
