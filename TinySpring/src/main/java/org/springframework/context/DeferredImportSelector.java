package org.springframework.context;

import org.springframework.core.env.Environment;

/**
 * @author hch
 * @date 2026/10/21
 */
public interface DeferredImportSelector {

	String[] selectImports(
		Class<?> importingClass,
		ClassLoader classLoader
	);

	default String[] selectImports(
		Class<?> importingClass,
		ClassLoader classLoader,
		Environment environment) {

		return selectImports(importingClass, classLoader);
	}

}
