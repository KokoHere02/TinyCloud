package org.batis.scripting.xmltags;

import org.batis.scripting.SimpleExpressionEvaluator;

/**
 * @author hch
 * @date 2026/9/29
 */
public class IfSqlNode implements SqlNode{

	private final SimpleExpressionEvaluator expressionEvaluator;
	private final SqlNode contents;

	public IfSqlNode(SimpleExpressionEvaluator expressionEvaluator, SqlNode contents) {
		this.expressionEvaluator = expressionEvaluator;
		this.contents = contents;
	}

	@Override
	public void apply(DynamicContext context) {
		if (expressionEvaluator.evaluate(context.getParameter())) {
			contents.apply(context);
		}
	}

}