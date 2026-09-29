package org.batis.scripting.xmltags;

/**
 * @author hch
 * @date 2026/9/29
 */
public class SetSqlNode implements SqlNode{

	private final SqlNode contents;

	public SetSqlNode(SqlNode contents) {
		this.contents = contents;
	}

	@Override
	public void apply(DynamicContext context) {
		DynamicContext inner =
			new DynamicContext(context.getParameter());
		contents.apply(inner);
		String sql = inner.getSql();
		if (sql.isBlank()) {
			throw new IllegalArgumentException("No fields to update.");
		}
		if (sql.endsWith(",")) {
			sql = sql.substring(0, sql.length() - 1);
		}
		context.appendSql("set " + sql);
	}

}