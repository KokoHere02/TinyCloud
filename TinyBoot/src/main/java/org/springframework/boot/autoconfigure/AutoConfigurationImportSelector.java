package org.springframework.boot.autoconfigure;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.context.DeferredImportSelector;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.env.Environment;

/**
 * @author hch
 * @date 2026/10/21
 */
public class AutoConfigurationImportSelector implements DeferredImportSelector {

	private final AutoConfigurationLoader loader =
		new AutoConfigurationLoader();
	private final AutoConfigurationSorter sorter =
		new AutoConfigurationSorter();

	@Override
	public String[] selectImports(
		Class<?> importingClass,
		ClassLoader classLoader
	) {
		List<String> candidates = loader.load(classLoader);

		return candidates.toArray(String[]::new);
	}

	@Override
	public String[] selectImports(
		Class<?> importingClass,
		ClassLoader classLoader,
		Environment environment
		) {
		List<String> candidates = loader.load(classLoader);

		Set<String> exclusions = collectExclusions(
			importingClass,
			environment
		);

		List<String> remaining = candidates.stream()
			.filter(name -> !exclusions.contains(name))
			.toList();

		List<String> sorted = sorter.sort(
			remaining,
			classLoader
		);

		return sorted.toArray(String[]::new);
	}

	private Set<String> collectExclusions(
		Class<?> importingClass,
		Environment environment) {

		Set<String> exclusions = new LinkedHashSet<>();

		// 读取启动类上的 @SpringBootApplication。
		for (SpringBootApplication annotation :
			AnnotationUtils.findAnnotations(
				importingClass,
				SpringBootApplication.class)) {

			addExcludedClasses(exclusions, annotation.exclude());
			addExcludedNames(exclusions, annotation.excludeName());
		}

		// 同时支持直接使用或通过组合注解使用 @EnableAutoConfiguration。
		for (EnableAutoConfiguration annotation :
			AnnotationUtils.findAnnotations(
				importingClass,
				EnableAutoConfiguration.class)) {

			addExcludedClasses(exclusions, annotation.exclude());
			addExcludedNames(exclusions, annotation.excludeName());
		}

		// Environment 已处理配置文件、Profile、命令行等优先级。
		String configured = environment.getProperty(
			"spring.autoconfigure.exclude"
		);

		if (configured != null) {
			addExcludedNames(exclusions, configured.split(","));
		}

		return exclusions;
	}

	private void addExcludedClasses(
		Set<String> exclusions,
		Class<?>[] classes) {

		for (Class<?> type : classes) {
			exclusions.add(type.getName());
		}
	}

	private void addExcludedNames(
		Set<String> exclusions,
		String[] names) {

		for (String name : names) {
			String trimmed = name.trim();

			if (!trimmed.isEmpty()) {
				exclusions.add(trimmed);
			}
		}
	}

}