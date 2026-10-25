package org.springframework.context.annotation;

import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.context.DeferredImportSelector;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.env.StandardEnvironment;

/**
 * @author hch
 * @date 2026/10/14
 */
public class ConfigurationClassParser {

	private final Set<Class<?>> processedClasses = new HashSet<>();
	private final Set<String> scannedPackages = new LinkedHashSet<>();
	private final List<DeferredImport> deferredImports =
		new ArrayList<>();
	private final List<DeferredConfiguration> deferredConfigurations = new ArrayList<>();
	private final Set<Class<?>> queuedConfigurations = new HashSet<>();
	private final List<DeferredBeanMethod> deferredBeanMethods = new ArrayList<>();
	private final Set<String> importedNames = new LinkedHashSet<>();
	private final ConditionContext conditionContext;
	private int importCursor;
	private int configurationCursor;
	private int methodCursor;

	public ConfigurationClassParser() {
		this(null);
	}

	public ConfigurationClassParser(ConditionContext conditionContext) {
		this.conditionContext = conditionContext;
	}

	private ConditionEvaluator evaluator(BeanDefinitionRegistry registry) {
		if (conditionContext != null) {
			return new ConditionEvaluator(conditionContext);
		}
		return new ConditionEvaluator(new DefaultConditionContext(
			new StandardEnvironment(), defaultClassLoader(), registry));
	}

	private ClassLoader defaultClassLoader() {
		ClassLoader loader = Thread.currentThread().getContextClassLoader();
		return loader != null ? loader : ConfigurationClassParser.class.getClassLoader();
	}

	/** Filter all existing roots before parsing any of their methods or imports. */
	public void processConfigurations(String[] names, BeanDefinitionRegistry registry) {
		List<DeferredConfiguration> roots = new ArrayList<>();
		for (String name : names) {
			BeanDefinition definition = registry.getBeanDefinition(name);
			// A factory method's return type is a product, not a configuration root.
			if (definition.getFactoryMethod() == null
				&& shouldRegisterConfiguration(name, definition, registry)) {
				roots.add(new DeferredConfiguration(name, definition));
			}
		}
		for (DeferredConfiguration root : roots) {
			processAccepted(root.beanName(), root.definition().getBeanClass(), registry);
		}
	}

	public void process(Class<?> configurationClass, BeanDefinitionRegistry registry) {
		process(AnnotationBeanNameGenerator.generateBeanName(configurationClass), configurationClass, registry);
	}

	public void process(
		String configurationBeanName,
		Class<?> configurationClass,
		BeanDefinitionRegistry registry
	) {
		BeanDefinition definition = new BeanDefinition(configurationClass);
		if (registry.containsBeanDefinition(configurationBeanName)) {
			BeanDefinition existing = registry.getBeanDefinition(configurationBeanName);
			if (existing.getFactoryMethod() == null && existing.getBeanClass().equals(configurationClass)) {
				definition = existing;
			}
		}
		if (shouldRegisterConfiguration(configurationBeanName, definition, registry)) {
			processAccepted(configurationBeanName, configurationClass, registry);
		}
	}

	private boolean shouldRegisterConfiguration(String name, BeanDefinition definition,
		BeanDefinitionRegistry registry) {
		Class<?> type = definition.getBeanClass();
		if (processedClasses.contains(type)) {
			return true;
		}
		ConditionEvaluator evaluator = evaluator(registry);
		boolean skip = evaluator.shouldSkip(type, ConditionPhase.PARSE_CONFIGURATION);
		boolean defer = !skip && evaluator.hasConditions(type, ConditionPhase.REGISTER_BEAN);
		if (skip || defer) {
			// Roots/XML scans may already have registered this exact definition.
			if (registry.containsBeanDefinition(name) && registry.getBeanDefinition(name) == definition) {
				registry.removeBeanDefinition(name);
			}
			if (defer && queuedConfigurations.add(type)) {
				deferredConfigurations.add(new DeferredConfiguration(name, definition));
			}
			return false;
		}
		return true;
	}

	private void processAccepted(String configurationBeanName, Class<?> configurationClass,
		BeanDefinitionRegistry registry) {
		if (!processedClasses.add(configurationClass)) {
			return;
		}
		processComponentScans(configurationClass, registry);

		for (Method method : getCandidateMethods(configurationClass)) {
			Bean bean = method.getAnnotation(Bean.class);

			if (bean != null) {
				ConditionEvaluator evaluator = evaluator(registry);
				if (evaluator.shouldSkip(method, ConditionPhase.PARSE_CONFIGURATION)) {
					continue;
				}
				if (evaluator.hasConditions(method, ConditionPhase.REGISTER_BEAN)) {
					deferredBeanMethods.add(new DeferredBeanMethod(configurationBeanName, method));
				} else {
					registerBeanMethod(configurationBeanName, method, registry);
				}
			}
		}
		for (Class<?> importedClass : getImports(configurationClass)) {
			if (DeferredImportSelector.class.isAssignableFrom(importedClass)) {
				deferredImports.add(new DeferredImport(
					configurationClass,
					importedClass.asSubclass(DeferredImportSelector.class)
				));
				continue;
			}
			if (ImportBeanDefinitionRegistrar.class.isAssignableFrom(importedClass)) {
				ImportBeanDefinitionRegistrar registrar = createRegistrar(importedClass);
				registrar.registerBeanDefinitions(configurationClass, registry);
				continue;
			}

			registerAndProcessConfiguration(registry, importedClass);
		}
	}

	private void processComponentScans(Class<?> configurationClass, BeanDefinitionRegistry registry) {
		ComponentScan[] declared = configurationClass.getDeclaredAnnotationsByType(ComponentScan.class);
		// A local scan (including a repeatable container) replaces composed default scans.
		List<ComponentScan> scans = declared.length > 0
			? java.util.Arrays.asList(declared)
			: AnnotationUtils.findAnnotations(configurationClass, ComponentScan.class);
		Set<String> packages = new LinkedHashSet<>();
		for (ComponentScan scan : scans) {
			boolean hasPackage = false;
			for (String basePackage : scan.value()) {
				if (!basePackage.isBlank()) {
					packages.add(basePackage.trim());
					hasPackage = true;
				}
			}
			if (!hasPackage) {
				packages.add(configurationClass.getPackageName());
			}
		}
		packages.removeAll(scannedPackages);
		if (packages.isEmpty()) {
			return;
		}
		// Mark before parsing scanned configurations, which may scan the same package again.
		scannedPackages.addAll(packages);
		ClassPathBeanDefinitionScanner scanner = new ClassPathBeanDefinitionScanner(registry,
			candidate -> shouldRegisterConfiguration(
				AnnotationBeanNameGenerator.generateBeanName(candidate.getBeanClass()), candidate, registry));
		for (String name : scanner.doScan(packages.toArray(String[]::new))) {
			process(name, registry.getBeanDefinition(name).getBeanClass(), registry);
		}
	}

	private void registerBeanMethod(String configurationBeanName, Method method,
		BeanDefinitionRegistry registry) {
		if (method.getReturnType() == void.class
			|| java.lang.reflect.Modifier.isAbstract(method.getModifiers())) {
			throw new BeansException("Invalid @Bean method: " + method);
		}
		BeanDefinition beanDefinition = new BeanDefinition(method.getReturnType());
		String[] names = method.getAnnotation(Bean.class).value();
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

	private void registerAndProcessConfiguration(
		BeanDefinitionRegistry registry,
		Class<?> importedClass) {
		if (processedClasses.contains(importedClass)) {
			return;
		}
		String beanName = AnnotationBeanNameGenerator.generateBeanName(importedClass);
		BeanDefinition definition = new BeanDefinition(importedClass);
		if (!shouldRegisterConfiguration(beanName, definition, registry)) {
			return;
		}
		registerConfiguration(beanName, definition, registry);
		processAccepted(beanName, importedClass, registry);
	}

	private void registerConfiguration(String beanName, BeanDefinition definition,
		BeanDefinitionRegistry registry) {
		if (registry.containsBeanDefinition(beanName)) {
			BeanDefinition existing = registry.getBeanDefinition(beanName);
			if (existing.getFactoryMethod() != null || !existing.getBeanClass().equals(definition.getBeanClass())) {
				throw new BeansException("Conflicting imported bean name: " + beanName);
			}
		} else {
			registry.registerBeanDefinition(beanName, definition);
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

	public void processDeferredImports(
		BeanDefinitionRegistry registry,
		ClassLoader classLoader
	) {
		if (classLoader == null) {
			classLoader = defaultClassLoader();
		}
		try {
			while (importCursor < deferredImports.size()) {
				DeferredImport pending = deferredImports.get(importCursor++);
				DeferredImportSelector selector = pending.selectorType().
					getDeclaredConstructor().newInstance();
				var environment = conditionContext != null
					? conditionContext.getEnvironment()
					: new StandardEnvironment();
				String[] names = selector.selectImports(pending.importingClass, classLoader, environment);
				for (String name : names) {
					if (!importedNames.add(name)) {
						continue;
					}
					Class<?> type = Class.forName(name, false, classLoader);
					registerAndProcessConfiguration(registry, type);
				}

			}
		} catch (ReflectiveOperationException e) {
			throw new BeansException(
				"Failed to process deferred imports", e);
		}

	}

	/** Complete discovery before evaluating registry-dependent conditions; never instantiate beans here. */
	public void finishConfigurationProcessing(BeanDefinitionRegistry registry, ClassLoader classLoader) {
		processDeferredImports(registry, classLoader);
		while (configurationCursor < deferredConfigurations.size()
			|| methodCursor < deferredBeanMethods.size()) {
			if (configurationCursor < deferredConfigurations.size()) {
				DeferredConfiguration pending = deferredConfigurations.get(configurationCursor++);
				Class<?> type = pending.definition().getBeanClass();
				if (!evaluator(registry).shouldSkip(type, ConditionPhase.REGISTER_BEAN)) {
					registerConfiguration(pending.beanName(), pending.definition(), registry);
					processAccepted(pending.beanName(), type, registry);
					// Accepted configurations can introduce additional selectors and candidates.
					processDeferredImports(registry, classLoader);
				}
			} else {
				DeferredBeanMethod pending = deferredBeanMethods.get(methodCursor++);
				if (!evaluator(registry).shouldSkip(pending.method(), ConditionPhase.REGISTER_BEAN)) {
					registerBeanMethod(pending.ownerName(), pending.method(), registry);
				}
			}
		}
	}

	private record DeferredConfiguration(String beanName, BeanDefinition definition) {}
	private record DeferredBeanMethod(String ownerName, Method method) {}

	private record DeferredImport(
		Class<?> importingClass,
		Class<? extends DeferredImportSelector> selectorType) {
	}

}
