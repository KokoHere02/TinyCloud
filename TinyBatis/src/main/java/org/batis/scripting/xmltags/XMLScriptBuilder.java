package org.batis.scripting.xmltags;

import java.util.ArrayList;
import java.util.List;

import org.batis.builder.StaticSqlSource;
import org.batis.mapping.SqlSource;
import org.batis.scripting.SimpleExpressionEvaluator;
import org.dom4j.Element;
import org.dom4j.Node;

/**
 * @author hch
 * @date 2026/9/29
 */
public class XMLScriptBuilder {

	public SqlSource parseScriptNode(Element parent) {
		if (parent.elements().isEmpty()) {
			return new StaticSqlSource(parent.getStringValue());
		}
		return new DynamicSqlSource(parseDynamicTags(parent));
	}

	private SqlNode parseDynamicTags(Element parent) {
		List<SqlNode> children = new ArrayList<>();
		for (Node node : parent.content()) {
			if (node.getNodeType() == Node.TEXT_NODE
				|| node.getNodeType() == Node.CDATA_SECTION_NODE) {
				if (!node.getText().isBlank()) {
					children.add(new StaticTextSqlNode(node.getText()));
				}
			} else if (node instanceof Element element) {
				switch (node.getName()) {
					case "if" -> {
						String test = element.attributeValue("test");
						SqlNode sqlNode = parseDynamicTags(element);
						SimpleExpressionEvaluator evaluator = new SimpleExpressionEvaluator(test);
						children.add(new IfSqlNode(evaluator, sqlNode));
					}
					case "where" -> {
						SqlNode contents = parseDynamicTags(element);
						children.add(new WhereSqlNode(contents));
					}
					case "set" -> {
						SqlNode contents = parseDynamicTags(element);
						children.add(new SetSqlNode(contents));
					}
					case "foreach" -> {
						if (!element.elements().isEmpty()) {
							throw new IllegalArgumentException("Nested tags inside foreach are not supported yet");
						}
						children.add(new ForEachSqlNode(
							element.attributeValue("collection"),
							element.attributeValue("item"),
							element.attributeValue("open", ""),
							element.attributeValue("separator", ""),
							element.attributeValue("close",""),
							element.getStringValue()
						));
					}
					default ->throw new IllegalArgumentException(
						"Unsupported SQL tag: " + element.getName());
				}
			}
		}
		return new MixedSqlNode(children);
	}

}
