package org.springframework.boot.autoconfigure;

import java.util.List;

import org.springframework.context.DeferredImportSelector;

/**
 * @author hch
 * @date 2026/10/21
 */
public class AutoConfigurationImportSelector implements DeferredImportSelector {

	private final AutoConfigurationLoader loader =
		new AutoConfigurationLoader();

	@Override
	public String[] selectImports(Class<?> importingClass, ClassLoader classLoader) {
		List<String> candidates = loader.load(classLoader);

		return candidates.toArray(String[]::new);
	}

}