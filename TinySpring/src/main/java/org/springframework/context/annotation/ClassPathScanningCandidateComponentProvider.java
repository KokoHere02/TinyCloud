package org.springframework.context.annotation;

import java.io.File;
import java.lang.annotation.Annotation;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.stereotype.Component;

/**
 * @author hch
 * @date 2026/9/12
 */
public class ClassPathScanningCandidateComponentProvider {

	public Set<BeanDefinition> findCandidateComponents(String basePackage) {
		Set<BeanDefinition> candidate = new LinkedHashSet<>();


		Set<Class<?>> classes = scan(basePackage, Component.class);
		for (Class<?> clazz : classes) {
			BeanDefinition definition = new BeanDefinition(clazz);
			candidate.add(definition);
		}
		return candidate;
	}

	public Set<Class<?>> scan(String basePackage, Class<? extends Annotation> clazz) {
		Set<Class<?>> result =  new HashSet<>();
		String packagePath = basePackage.replace('.', '/');

		ClassLoader classLoader =
			Thread.currentThread().getContextClassLoader();

		try {
			URL resource = classLoader.getResource(packagePath);
			if (resource == null) {
				return result;
			}

			if ("file".equals(resource.getProtocol())) {
				File file = new File(resource.getFile());
				scanDirectory(file,basePackage, clazz, result);
			}
		} catch (Exception e) {
			throw new BeansException("scan package fail ",
				e
			);
		}
		return result;
	}

	private void scanDirectory(
		File directory,
		String packageName,
		Class<? extends Annotation> annotationClass,
		Set<Class<?>> result) {
		if (!directory.exists()) {
			return;
		}

		File[] files = directory.listFiles();

		if (files == null) {
			return;
		}

		for (File file : files) {
			if (file.isDirectory()) {
				String subPackage = packageName + "." + file.getName();
				scanDirectory(file, subPackage, annotationClass, result);
				continue;
			}
			String fileName = file.getName();
			if (!fileName.endsWith(".class")) {
				continue;
			}

			String simpleClassName = fileName.substring(0, fileName.length() - 6);
			String className = packageName + "." + simpleClassName;

			try {
				Class<?> clazz = Class.forName(className, false, Thread.currentThread().getContextClassLoader());
				if (isCandidateComponent(clazz) && hasAnnotation(clazz, annotationClass)) {
					result.add(clazz);
				}
			} catch (ClassNotFoundException e) {
				throw new RuntimeException(e);
			}
		}

	}

	protected boolean isCandidateComponent(
		Class<?> clazz) {
		return !clazz.isInterface()
			&& !clazz.isAnnotation()
			&& !Modifier.isAbstract(clazz.getModifiers());
	}

	private boolean hasAnnotation(
		Class<?> type,
		Class<? extends Annotation> target
	) {
		if (type.isAnnotationPresent(target)) {
			return true;
		}
		for (Annotation annotation : type.getDeclaredAnnotations()) {
			if (annotation.annotationType().isAnnotationPresent(target)) {
				return true;
			}
		}
		return false;
	}
}