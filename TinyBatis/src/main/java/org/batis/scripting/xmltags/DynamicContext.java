package org.batis.scripting.xmltags;

import java.util.HashMap;
import java.util.Map;

/**
 * @author hch
 * @date 2026/9/29
 */
public class DynamicContext {
	private final Object parameter;

	private final Map<String, Object> additionalParameters;

	private final StringBuilder sql = new StringBuilder();

	public DynamicContext(Object parameter) {
		this(parameter, new HashMap<>());
	}

	public DynamicContext(Object parameter, Map<String, Object> additionalParameters) {
		this.parameter = parameter;
		this.additionalParameters = additionalParameters;
	}

	public String bindLoopValue(Object value) {
		String name = "__foreach_" + additionalParameters.size();
		additionalParameters.put(name, value);
		return name;
	}

	public Map<String, Object> getAdditionalParameters() {
		return additionalParameters;
	}

	public DynamicContext newChild() {
		return new DynamicContext(parameter, additionalParameters);
	}

	public Object getParameter() {
		return parameter;
	}

	public void appendSql(String fragment) {
		if (fragment != null && !fragment.isBlank()) {
			sql.append(fragment.trim()).append(' ');
		}
	}

	public String getSql() {
		return sql.toString().trim();
	}

}