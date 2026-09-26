package org.batis.mapping;

/**
 * @author hch
 * @date 2026/9/26
 */
public class ParameterMapping {

	private final String property;

	public ParameterMapping(String property) {
		this.property = property;
	}

	public String getProperty() {
		return property;
	}

}