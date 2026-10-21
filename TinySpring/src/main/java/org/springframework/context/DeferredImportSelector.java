package org.springframework.context;

/**
 * @author hch
 * @date 2026/10/21
 */
public interface DeferredImportSelector {

	String[] selectImports(
		Class<?> importingClass,
		ClassLoader classLoader
	);

}
