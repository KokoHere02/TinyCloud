package org.springframework.core.env;

import java.util.Map;

/**
 * @author hch
 * @date 2026/10/20
 */
public class MapPropertySource extends EnumerablePropertySource<Map<String, Object>>{

	public MapPropertySource(String name, Map<String, Object> source) {
		super(name, source);
	}

	@Override
	public String[] getPropertyNames() {
		return source.keySet().toArray(String[]::new);
	}

	@Override
	public Object getProperty(String key) {
		return source.get(key);
	}

}
