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
			"age == 1e2"}) {
			IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> evaluate(expression, Map.of("age", 18)));
			assertTrue(error.getMessage(), error.getMessage().startsWith("Unsupported"));
		}
	}

	@Test
	public void andRequiresEveryConditionToMatch() {
		String range = "age >= 18 and age < 30";
		assertTrue(evaluate(range, Map.of("age", 18)));
		assertTrue(evaluate(range, Map.of("age", 29)));
		assertFalse(evaluate(range, Map.of("age", 17)));
		assertFalse(evaluate(range, Map.of("age", 30)));
		assertTrue(evaluate("age >= 18 and age < 30 and enabled == true",
			Map.of("age", 20, "enabled", true)));
		assertFalse(evaluate("age >= 18 and age < 30 and enabled == true",
			Map.of("age", 20, "enabled", false)));
	}

	@Test
	public void andSupportsNullAndEmptyStringGuards() {
		SimpleExpressionEvaluator evaluator = new SimpleExpressionEvaluator("name != null and name != ''");
		assertFalse(evaluator.evaluate(Collections.singletonMap("name", null)));
		assertFalse(evaluator.evaluate(Map.of("name", "")));
		assertTrue(evaluator.evaluate(Map.of("name", "Alice")));
		User user = new User();
		assertFalse(evaluator.evaluate(user));
		user.setName("Bob");
		assertTrue(evaluator.evaluate(user));
	}

	@Test
	public void falseConditionShortCircuitsMissingProperties() {
		Map<String, Object> parameter = Map.of("age", 20);
		// missing 不存在；如果右侧仍被求值，这里会抛异常。
		assertFalse(evaluate("age < 18 and missing == null", parameter));
		assertFalse(evaluate("age >= 18 and age < 20 and missing == null", parameter));
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> evaluate("age >= 18 and missing == null", parameter));
		assertEquals("Missing query parameter:missing", error.getMessage());
	}

	@Test
	public void andInsideStringsOrPropertyNamesIsNotSplit() {
		assertTrue(evaluate("name == 'Tom and Jerry'", Map.of("name", "Tom and Jerry")));
		assertTrue(evaluate("name == 'Tom and Jerry' and age >= 18",
			Map.of("name", "Tom and Jerry", "age", 20)));
		assertTrue(evaluate("brand == 'and' and android == true",
			Map.of("brand", "and", "android", true)));
		assertTrue(evaluate("name == ' and ' and age == 20",
			Map.of("name", " and ", "age", 20)));
	}

	@Test
	public void andAcceptsTabsNewlinesAndRepeatedWhitespace() {
		assertTrue(evaluate("  age>=18\tand\n age<30   and\t enabled==true  ",
			Map.of("age", 20, "enabled", true)));
	}

	@Test
	public void missingConditionsAroundAndAreRejected() {
		for (String expression : new String[]{"and age == 18", "age == 18 and",
			"age == 18 and and age < 30"}) {
			IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> evaluate(expression, Map.of("age", 18)));
			assertEquals("Missing condition around 'and'", error.getMessage());
		}
	}

	@Test
	public void unclosedStringsHaveExplicitParseErrors() {
		for (String expression : new String[]{"age == 'unclosed", "name == 'Tom and Jerry"}) {
			IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> evaluate(expression, Map.of("age", 18, "name", "Tom")));
			assertEquals("Unclosed string: " + expression, error.getMessage());
		}
	}

	@Test
	public void orMatchesAnyConditionIncludingLaterGroups() {
		String expression = "age < 18 or enabled == true";
		assertTrue(evaluate(expression, Map.of("age", 17, "enabled", false)));
		assertTrue(evaluate(expression, Map.of("age", 20, "enabled", true)));
		assertTrue(evaluate(expression, Map.of("age", 17, "enabled", true)));
		assertFalse(evaluate(expression, Map.of("age", 20, "enabled", false)));
		assertTrue(evaluate("age == 18 or age == 20 or age == 30", Map.of("age", 30)));
		assertFalse(evaluate("age == 18 or age == 20 or age == 30", Map.of("age", 40)));
	}

	@Test
	public void andHasHigherPrecedenceThanOr() {
		// true or (false and false) 必须为 true，不能从左到右计算成 false。
		assertTrue(evaluate("age == 20 or age == 30 and enabled == true",
			Map.of("age", 20, "enabled", false)));
		String expression = "age >= 18 and age < 30 or enabled == true";
		assertTrue(evaluate(expression, Map.of("age", 20, "enabled", false)));
		assertTrue(evaluate(expression, Map.of("age", 10, "enabled", true)));
		assertFalse(evaluate(expression, Map.of("age", 30, "enabled", false)));
	}

	@Test
	public void trueOrGroupShortCircuitsMissingProperties() {
		Map<String, Object> parameter = Map.of("age", 20);
		assertTrue(evaluate("age == 20 or missing == null", parameter));
		assertTrue(evaluate("age >= 18 and age < 30 or missing == null", parameter));
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> evaluate("age < 18 or missing == null", parameter));
		assertEquals("Missing query parameter:missing", error.getMessage());
		// and 组失败只跳过本组后续条件，仍需继续计算下一个 or 组。
		assertTrue(evaluate("age < 18 and missing == null or age == 20", parameter));
	}

	@Test
	public void orInsideQuotedStringsAndPropertyNamesIsPreserved() {
		assertTrue(evaluate("name == 'Tom or Jerry'", Map.of("name", "Tom or Jerry")));
		assertTrue(evaluate("name == 'Tom or Jerry' or age == 20",
			Map.of("name", "Other", "age", 20)));
		assertTrue(evaluate("order == 'or' or color == 'orange'",
			Map.of("order", "other", "color", "orange")));
		assertTrue(evaluate("name == 'Tom and Jerry or Bob' and age == 20 or age == 30",
			Map.of("name", "Tom and Jerry or Bob", "age", 20)));
	}

	@Test
	public void orAcceptsWhitespaceAndReusesCurrentPojoValues() {
		SimpleExpressionEvaluator evaluator = new SimpleExpressionEvaluator(
			" age<18\tor\nage>=30  or\t name=='Alice' ");
		User user = new User();
		user.setAge(20);
		user.setName("Alice");
		assertTrue(evaluator.evaluate(user));
		user.setName("Bob");
		assertFalse(evaluator.evaluate(user));
		user.setAge(30);
		assertTrue(evaluator.evaluate(user));
	}

	@Test
	public void missingConditionsAroundOrAreRejected() {
		for (String expression : new String[]{"or age == 18", "age == 18 or",
			"age == 18 or or age < 30"}) {
			IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> evaluate(expression, Map.of("age", 18)));
			assertEquals("Missing condition around 'or'", error.getMessage());
		}
	}

	private static boolean evaluate(String expression, Object parameter) {
		return new SimpleExpressionEvaluator(expression).evaluate(parameter);
	}
}
