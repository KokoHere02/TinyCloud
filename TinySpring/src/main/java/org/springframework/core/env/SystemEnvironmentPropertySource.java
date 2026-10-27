package org.springframework.core.env;

import java.util.Locale;
import java.util.Map;

/**
 * @author hch
 * @date 2026/10/20
 */
public class SystemEnvironmentPropertySource extends EnumerablePropertySource<Map<String, String>>{

	public SystemEnvironmentPropertySource(String name, Map<String, String> source) {
		super(name, source);
	}

	@Override
	public String[] getPropertyNames() {
		return source.keySet().toArray(String[]::new);
	}

	@Override
	public Object getProperty(String key) {
		Object value = source.get(key);

		if (value != null) {
			return value;
		}

		String envKey = key.replace('.', '_')
			.replace('-', '_')
			.toUpperCase(Locale.ROOT);

		return source.get(envKey);
	}

}
