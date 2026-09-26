package org.batis.mapping;

import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author hch
 * @date 2026/9/26
 */
public class SqlParser {

	private static final Pattern PARAMETER =
		Pattern.compile("#\\{\\s*([a-zA-Z_$][a-zA-Z0-9_$]*)\\s*}");

	public static BoundSql parse(String sql, Object parameterObject) {
		ArrayList<ParameterMapping> parameterMappings = new ArrayList<>();
		Matcher matcher = PARAMETER.matcher(sql);
		StringBuffer parseSql = new StringBuffer();
		while (matcher.find()) {
			parameterMappings.add(new ParameterMapping(matcher.group(1)));
			matcher.appendReplacement(parseSql, "?");
		}
		matcher.appendTail(parseSql);
		return new BoundSql(
			parseSql.toString(),
			parameterMappings,
			parameterObject)
			;
	}

}