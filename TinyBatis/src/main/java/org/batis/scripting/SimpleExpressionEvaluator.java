package org.batis.scripting;

/**
 * @author hch
 * @date 2026/9/29
 */
public class SimpleExpressionEvaluator {

	private String expression;

	public SimpleExpressionEvaluator(String expression) {
		this.expression = expression;
	}

	public boolean evaluate(Object parameterObject) {
		if (expression == null || expression.isBlank()) {
			return false;
		}

		String[] parts = expression.trim().split("\\s+");

		if (parts.length != 3) {
			throw new IllegalArgumentException(
				"Unsupported expression: " + expression
			);
		}
		String property = parts[0];
		String operator = parts[1];
		String expected = parts[2];

		if (!"null".equals(expected)) {
			throw new IllegalArgumentException(
				"Only null comparison is supported now: " + expression
			);
		}
		Object value = getPropertyValue(parameterObject, property);

		return switch (operator) {
			case "!=" -> value != null;
			case "==" -> value == null;
			default -> throw new IllegalArgumentException(
				"Unsupported operator: " + operator
			);
		};
	}

	private Object getPropertyValue(Object object, String property) {
		if (object == null) {
			return null;
		}

		try {
			var field = object.getClass().getDeclaredField(property);
			field.setAccessible(true);
			return field.get(object);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(
				"Cannot read property: " + property, e
			);
		}
	}

}