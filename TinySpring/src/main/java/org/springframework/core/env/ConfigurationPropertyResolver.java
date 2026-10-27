package org.springframework.core.env;

import java.util.List;

/**
 * @author hch
 * @date 2026/10/27
 */
public interface ConfigurationPropertyResolver {
	ConfigurationProperty find(String path);

	boolean hasDescendants(String prefix);

	List<Integer> findIndexes(String prefix);

	List<String> findMapKeys(String prefix);
}
