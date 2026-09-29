package org.batis.scripting.xmltags;

/**
 * @author hch
 * @date 2026/9/29
 */
public class WhereSqlNode implements SqlNode{

	private final SqlNode contents;

	public WhereSqlNode(SqlNode contents) {
		this.contents = contents;
	}

	@Override
	public void apply(DynamicContext context) {
		DynamicContext inner =
			new DynamicContext(context.getParameter());
		contents.apply(inner);

		String sql = inner.getSql();
		if (sql.isBlank()) {
			return;
		}
		sql = sql.replaceFirst("(?i)^(AND|OR)\\s+", "");
		context.appendSql("where " + sql);
	}

}