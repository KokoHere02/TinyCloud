package org.springframework.context.annotation;

import java.io.File;
import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.JarURLConnection;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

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
			Enumeration<URL> resources = classLoader.getResources(packagePath);
			while (resources.hasMoreElements()) {
				URL resource = resources.nextElement();
				if (resource == null) {
					return result;
				}

				if ("file".equals(resource.getProtocol())) {
					scanDirectory(
						new File(resource.toURI()), basePackage, clazz, result);
				} else if ("jar".equals(resource.getProtocol())) {
					scanJar(resource, packagePath, clazz, result);
				}
			}

		} catch (Exception e) {
			throw new BeansException("scan package fail ",
				e
			);
		}
		return result;
	}

	private void scanJar(
		URL resource,
		String packagePath,
		Class<? extends Annotation> clazz,
		Set<Class<?>> result
	) throws IOException {
		JarURLConnection connection = (JarURLConnection) resource.openConnection();
		// Own this JarFile so closing it cannot invalidate a cached class-loader resource.
		connection.setUseCaches(false);
		String prefix = packagePath.endsWith("/") ? packagePath : packagePath + "/";
		try (JarFile jarFile = connection.getJarFile()) {
			Enumeration<JarEntry> entries = jarFile.entries();
			while (entries.hasMoreElements()) {
				JarEntry entry = entries.nextElement();
				String name = entry.getName();
				if (entry.isDirectory() || !name.startsWith(prefix) || !name.endsWith(".class")
					|| name.endsWith("/module-info.class") || name.endsWith("/package-info.class")) {
					continue;
				}
				String className = name.substring(0, name.length() - ".class".length()).replace('/', '.');
				addCandidate(className, clazz, result);
			}
		}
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

			addCandidate(className, annotationClass, result);
		}

	}

	private void addCandidate(String className, Class<? extends Annotation> annotationClass, Set<Class<?>> result) {
		try {
			Class<?> type = Class.forName(className, false, Thread.currentThread().getContextClassLoader());
			if (isCandidateComponent(type) && hasAnnotation(type, annotationClass)) {
				result.add(type);
			}
		} catch (ClassNotFoundException error) {
			throw new BeansException("Could not load scanned class " + className, error);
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
