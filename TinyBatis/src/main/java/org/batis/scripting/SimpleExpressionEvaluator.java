package org.batis.scripting;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author hch
 * @date 2026/9/29
 */
public class SimpleExpressionEvaluator {

	private String expression;

	private static final Pattern COMPARISON = Pattern.compile(
		"^\\s*([a-zA-Z_$][a-zA-Z0-9_$]*)\\s*(==|!=|>=|<=|>|<)\\s*(.*?)\\s*$"
	);

	public SimpleExpressionEvaluator(String expression) {
		this.expression = expression;
	}

	public boolean evaluate(Object parameterObject) {
		if (expression == null || expression.isBlank()) {
			return false;
		}

		for (String group : splitByKeyword(expression, "or")) {
			if (evaluateAnd(group, parameterObject)) {
				return true;
			}
		}
		return false;
	}

	private boolean evaluateAnd(String expression, Object parameterObject) {
		for (String condition : splitByKeyword(expression, "and")) {
			if (!ecaluateComparison(parameterObject, condition)) {
				return false;
			}
		}
		return true;
	}

	private List<String> splitByKeyword(String expression, String keyword) {
		List<String> conditions = new ArrayList<>();

		boolean inString = false;
		int start = 0;

		for (int i = 0; i < expression.length(); i++) {
			char current = expression.charAt(i);

			if (current == '\'') {
				inString = !inString;
				continue;
			}

			if (inString) {
				continue;
			}
			int end = i + keyword.length();

			boolean isAnd =
				expression.startsWith(keyword, i)
					&& (i == 0
					|| Character.isWhitespace(expression.charAt(i - 1)))
					&& (end == expression.length()
					|| Character.isWhitespace(expression.charAt(end)));

			if (isAnd) {
				addCondition(conditions, expression.substring(start, i), keyword);

				i += 2;
				start = end;
				i = end - 1;
			}
		}

		if (inString) {
			throw new IllegalArgumentException("Unclosed string: " + expression);
		}

		addCondition(conditions, expression.substring(start), keyword);
		return conditions;
	}

	private void addCondition(List<String> conditions, String text, String keyword) {
		String condition = text.trim();
		if (condition.isEmpty()) {
			throw new IllegalArgumentException("Missing condition around '"+  keyword +"'");
		}
		conditions.add(condition);
	}

	private boolean ecaluateComparison(Object parameterObject, String expression) {
		Matcher matcher = COMPARISON.matcher(expression);
		if (!matcher.matches()) {
			throw new IllegalArgumentException(
				"Unsupported expression: " + expression);
		}
		String property = matcher.group(1);
		String operator = matcher.group(2);
		String literal = matcher.group(3);

		Object left = PropertyAccessor.readProperty(parameterObject, property);
		Object right = parseLiteral(literal);

		return compare(left, operator, right);
	}

	private Object parseLiteral(String text) {
		if ("null".equals(text)) {
			return null;
		}
		if ("true".equals(text) || "false".equals(text)) {
			return Boolean.valueOf(text);
		}

		// 第一版支持单引号字符串，暂不支持引号或反斜杠转义
		if (text.matches("'[^'\\\\]*'")) {
			return text.substring(1, text.length() - 1);
		}

		if (text.matches("-?\\d+(\\.\\d+)?")) {
			return new BigDecimal(text);
		}

		throw new IllegalArgumentException(
			"Unsupported literal: " + text);
	}

	private boolean compare(Object left, String operator, Object right) {
		if ("==".equals(operator) || "!=".equals(operator)) {
			boolean equal;

			if (left == null || right == null) {
				equal = left == right;
			} else if (left instanceof Number a && right instanceof Number b) {
				equal = number(a).compareTo(number(b)) == 0;
			} else if (left instanceof String && right instanceof String
				|| left instanceof Boolean && right instanceof Boolean) {
				equal = left.equals(right);
			} else {
				throw new IllegalArgumentException(
					"Incompatible comparison types");
			}

			return "==".equals(operator) == equal;
		}

		if (left == null || right == null) {
			return false;
		}

		if (!(left instanceof Number a) || !(right instanceof Number b)) {
			throw new IllegalArgumentException(
				"Ordered comparison requires numbers");
		}

		int result = number(a).compareTo(number(b));

		return switch (operator) {
			case ">"  -> result > 0;
			case ">=" -> result >= 0;
			case "<"  -> result < 0;
			case "<=" -> result <= 0;
			default -> throw new IllegalArgumentException(
				"Unsupported operator: " + operator);
		};
	}

	private BigDecimal number(Number value) {
		return new BigDecimal(value.toString());
	}


}
