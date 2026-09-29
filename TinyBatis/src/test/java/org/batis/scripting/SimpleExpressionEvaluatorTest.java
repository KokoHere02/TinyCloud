package org.batis.scripting;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Map;

import org.batis.entity.User;
import org.junit.Test;

import static org.junit.Assert.*;

public class SimpleExpressionEvaluatorTest {

	@Test
	public void nullComparisonsSupportMapAndNullParameter() {
		Map<String, Object> parameter = Collections.singletonMap("name", null);
		assertTrue(evaluate("name == null", parameter));
		assertFalse(evaluate("name != null", parameter));
		assertTrue(evaluate("name != null", Map.of("name", "Alice")));
		assertFalse(evaluate("name == null", Map.of("name", "Alice")));
		assertTrue(evaluate("name == null", null));
	}

	@Test
	public void stringsCompareByValueAndPreserveSpaces() {
		assertTrue(evaluate("name == 'Alice Smith'", Map.of("name", new String("Alice Smith"))));
		assertFalse(evaluate("name != 'Alice Smith'", Map.of("name", "Alice Smith")));
		assertTrue(evaluate("name != ''", Map.of("name", "Alice")));
		assertTrue(evaluate("name == ''", Map.of("name", "")));
		assertTrue(evaluate("name == ' Alice '", Map.of("name", " Alice ")));
		assertFalse(evaluate("name == 'null'", Collections.singletonMap("name", null)));
	}

	@Test
	public void booleanLiteralsCompareBothValues() {
		assertTrue(evaluate("enabled == true", Map.of("enabled", true)));
		assertFalse(evaluate("enabled == true", Map.of("enabled", false)));
		assertTrue(evaluate("enabled == false", Map.of("enabled", false)));
		assertTrue(evaluate("enabled != false", Map.of("enabled", true)));
	}

	@Test
	public void numericEqualityIgnoresJavaTypeAndDecimalScale() {
		for (Number value : new Number[]{18, 18L, 18.0, new BigDecimal("18.00")}) {
			assertTrue(evaluate("age==18", Map.of("age", value)));
			assertFalse(evaluate("age!=18.0", Map.of("age", value)));
		}
		assertTrue(evaluate("age != 18", Map.of("age", 19)));
	}

	@Test
	public void orderedComparisonsHandleBoundariesNegativeAndDecimalValues() {
		Map<String, Object> parameter = Map.of("age", 18);
		assertFalse(evaluate("age > 18", parameter));
		assertTrue(evaluate("age >= 18", parameter));
		assertFalse(evaluate("age < 18", parameter));
		assertTrue(evaluate("age <= 18", parameter));
		assertTrue(evaluate("age > 17", parameter));
		assertFalse(evaluate("age >= 19", parameter));
		assertTrue(evaluate("age < 19", parameter));
		assertFalse(evaluate("age <= 17", parameter));
		assertTrue(evaluate(" amount >= -2.50 ", Map.of("amount", new BigDecimal("-2.5"))));
		assertTrue(evaluate("amount < -2.49", Map.of("amount", new BigDecimal("-2.5"))));
	}

	@Test
	public void orderedComparisonWithNullIsFalse() {
		for (String operator : new String[]{">", ">=", "<", "<="}) {
			assertFalse(evaluate("age " + operator + " 18", Collections.singletonMap("age", null)));
			assertFalse(evaluate("age " + operator + " null", Map.of("age", 18)));
		}
	}

	@Test
	public void evaluatorReadsPojoGettersAndCurrentValues() {
		User user = new User();
		user.setAge(20);
		SimpleExpressionEvaluator evaluator = new SimpleExpressionEvaluator("age >= 18");
		assertTrue(evaluator.evaluate(user));
		user.setAge(17);
		assertFalse(evaluator.evaluate(user));
		user.setAge(null);
		assertFalse(evaluator.evaluate(user));
	}

	@Test
	public void missingMapKeyIsNotTreatedAsNull() {
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> evaluate("name == null", Map.of("age", 18)));
		assertEquals("Missing query parameter:name", error.getMessage());
	}

	@Test
	public void incompatibleTypesAndNonNumericOrderingAreRejected() {
		for (String expression : new String[]{"value == 18", "value != true", "value > 'A'"}) {
			IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> evaluate(expression, Map.of("value", "18")));
			assertTrue(error.getMessage(), error.getMessage().contains("comparison"));
		}
	}

	@Test
	public void malformedAndUnsupportedExpressionsAreRejectedExplicitly() {
		for (String expression : new String[]{"age = 18", "age", "age >=", "age == other",
			"age == 'unclosed", "age == 1e2", "age >= 18 and age < 30"}) {
			IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> evaluate(expression, Map.of("age", 18)));
			assertTrue(error.getMessage(), error.getMessage().startsWith("Unsupported"));
		}
	}

	private static boolean evaluate(String expression, Object parameter) {
		return new SimpleExpressionEvaluator(expression).evaluate(parameter);
	}
}
