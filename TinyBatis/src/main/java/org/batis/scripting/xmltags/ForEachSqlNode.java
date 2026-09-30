package org.batis.scripting.xmltags;

import java.util.List;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.batis.scripting.PropertyAccessor;

/**
 * @author hch
 * @date 2026/9/30
 */
public class ForEachSqlNode implements SqlNode{

	private final String collection;
	private final String item;
	private final String open;
	private final String separtor;
	private final String close;
	private final String body;

	public ForEachSqlNode(String collection, String item, String open, String separtor, String close, String body) {
		this.collection = collection;
		this.item = item;
		this.open = open;
		this.separtor = separtor;
		this.close = close;
		this.body = body;
	}

	@Override
	public void apply(DynamicContext context) {
		Object value = PropertyAccessor.readProperty(context.getParameter(), collection);
		if (!(value instanceof List<?> items)) {
			throw new IllegalArgumentException("foreach requires a List: " + collection);
		}
		if (items.isEmpty()) {
			throw new IllegalArgumentException("foreach collection must not be empty: " + collection);
		}

		StringJoiner sql = new StringJoiner(separtor, open, close);
		Pattern placeholder = Pattern.compile("#\\{\\s*" + Pattern.quote(item) + "\\s*}");

		for (Object element : items) {
			if (element != null && !PropertyAccessor.SimpleTypes.isSimpleType(element.getClass())) {
				throw new IllegalArgumentException(
					"foreach currently supports simple values only");
			}
			String name = context.bindLoopValue(element);
			String fragment = placeholder.matcher(body).replaceAll(Matcher.quoteReplacement("#{" + name + "}"));
			sql.add(fragment.trim());
		}
		context.appendSql(sql.toString());
	}

}