package org.springframework.boot.autoconfigure;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * @author hch
 * @date 2026/10/21
 */
public class AutoConfigurationLoader {

	private static final String IMPORTS_RESOURCE =
		"META-INF/tinyboot/AutoConfiguration.imports";

	public List<String> load(ClassLoader classLoader) {
		Set<String> candidates = new LinkedHashSet<>();

		try {
			Enumeration<URL> resources =
				classLoader.getResources(IMPORTS_RESOURCE);
			while (resources.hasMoreElements()) {
				URL resource = resources.nextElement();
				try (InputStream stream = resource.openStream();
				BufferedReader reader = new BufferedReader(
					new InputStreamReader( stream, StandardCharsets.UTF_8)
				)) {
					String line;

					while ((line = reader.readLine()) != null) {
						line = line.trim();
						if (line.isEmpty() || line.startsWith("#")) {
							continue;
						}
						candidates.add(line);
					}
				}
			}
		} catch (IOException e) {
			throw new IllegalStateException(
				"Failed to load auto configurations", e);
		}
		return new ArrayList<>(candidates);
	}

}