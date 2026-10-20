package org.springframework.core.env;

/**
 * @author hch
 * @date 2026/10/20
 */
public abstract class PropertySource<T> {

	protected final String name;
	protected final T source;

	protected PropertySource(String name, T source) {
		this.name = name;
		this.source = source;
	}

	public String getName() {
		return name;
	}

	public abstract Object getProperty(String key);
}
