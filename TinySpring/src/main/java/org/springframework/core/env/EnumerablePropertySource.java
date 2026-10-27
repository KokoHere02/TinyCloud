package org.springframework.core.env;

/**
 * @author hch
 * @date 2026/10/27
 */
public abstract class EnumerablePropertySource<T>
		extends PropertySource<T> {

	protected EnumerablePropertySource(String name, T source) {
		super(name, source);
	}

	public abstract String[] getPropertyNames();

}