package org.batis.scripting;

import java.math.BigDecimal;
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
