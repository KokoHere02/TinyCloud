package org.batis.scripting.xmltags;

import java.util.List;

/**
 * @author hch
 * @date 2026/9/29
 */
public class MixedSqlNode implements SqlNode{

	private final List<SqlNode> children;

	public MixedSqlNode(List<SqlNode> children) {
		this.children = List.copyOf(children);
	}

	@Override
	public void apply(DynamicContext context) {
		for (SqlNode child : children) {
			child.apply(context);
		}
	}

}