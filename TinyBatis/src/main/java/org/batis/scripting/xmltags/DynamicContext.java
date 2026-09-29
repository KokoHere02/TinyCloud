package org.batis.scripting.xmltags;

/**
 * @author hch
 * @date 2026/9/29
 */
public class DynamicContext {
	private final Object parameter;

	private final StringBuilder sql = new StringBuilder();

	public DynamicContext(Object parameter) {
		this.parameter = parameter;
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