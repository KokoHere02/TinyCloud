package org.batis.scripting.xmltags;

/**
 * @author hch
 * @date 2026/9/29
 */
public class StaticTextSqlNode implements SqlNode {

	private final String text;

	public StaticTextSqlNode(String text) {
		this.text = text;
	}

	@Override
	public void apply(DynamicContext context) {
		context.appendSql(text);
	}

}