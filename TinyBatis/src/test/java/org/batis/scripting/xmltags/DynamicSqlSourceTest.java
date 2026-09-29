package org.batis.scripting.xmltags;

import java.util.List;

import org.batis.entity.User;
import org.batis.scripting.SimpleExpressionEvaluator;
import org.batis.mapping.BoundSql;
import org.batis.mapping.ParameterMapping;
import org.batis.mapping.SqlParser;
import org.junit.Test;

import static org.junit.Assert.*;

public class DynamicSqlSourceTest {

	@Test
	public void textAndIfNodesPreserveOrderAndSeparateFragments() {
		DynamicContext context = new DynamicContext(user("Alice", null));
		queryTree().apply(context);
		assertEquals("SELECT name FROM users WHERE name = #{name} ORDER BY id", context.getSql());
	}

	@Test
	public void falseConditionSkipsItsContents() {
		DynamicContext context = new DynamicContext(user(null, null));
		queryTree().apply(context);
		assertEquals("SELECT name FROM users ORDER BY id", context.getSql());
	}

	@Test
	public void skippedConditionDoesNotLeaveParameterMappings() {
		DynamicContext context = new DynamicContext(user("Alice", null));
		SqlNode root = new MixedSqlNode(List.of(
			new StaticTextSqlNode("SELECT name FROM users WHERE name = #{name}"),
			new IfSqlNode(new SimpleExpressionEvaluator("age != null"),
				new StaticTextSqlNode("AND age = #{age}")),
			new StaticTextSqlNode("OR name = #{name}")
		));
		root.apply(context);
		BoundSql boundSql = SqlParser.parse(context.getSql(), context.getParameter());
		assertEquals("SELECT name FROM users WHERE name = ? OR name = ?", boundSql.getSql());
		// 同名占位符出现两次，仍需保留两次绑定；被跳过的 age 不应参与绑定。
		assertEquals(List.of("name", "name"), properties(boundSql));
	}

	@Test
	public void nestedConditionsOnlyApplyWhenTheirParentMatches() {
		SqlNode root = new MixedSqlNode(List.of(
			new StaticTextSqlNode("SELECT name FROM users"),
			new IfSqlNode(new SimpleExpressionEvaluator("age != null"),
				new MixedSqlNode(List.of(
					new StaticTextSqlNode("WHERE age >= #{age}"),
					new IfSqlNode(new SimpleExpressionEvaluator("name != null"),
						new StaticTextSqlNode("AND name = #{name}"))
				)))
		));
		DynamicContext enabled = new DynamicContext(user("Alice", 18));
		root.apply(enabled);
		assertEquals("SELECT name FROM users WHERE age >= #{age} AND name = #{name}", enabled.getSql());
		DynamicContext disabled = new DynamicContext(user("Alice", null));
		root.apply(disabled);
		assertEquals("SELECT name FROM users", disabled.getSql());
	}

	@Test
	public void sourceGeneratesFreshBoundSqlForEachInvocation() {
		DynamicSqlSource source = new DynamicSqlSource(queryTree());
		User alice = user("Alice", null);
		User absent = user(null, null);
		User bob = user("Bob", null);

		BoundSql first = source.getBoundSql(alice);
		assertNotNull("getBoundSql 应执行节点树并返回解析后的 BoundSql", first);
		assertEquals("SELECT name FROM users WHERE name = ? ORDER BY id", first.getSql());
		assertEquals(List.of("name"), properties(first));
		assertSame(alice, first.getParameterObject());

		BoundSql second = source.getBoundSql(absent);
		assertNotNull(second);
		assertEquals("SELECT name FROM users ORDER BY id", second.getSql());
		assertTrue(second.getParameterMappings().isEmpty());
		assertSame(absent, second.getParameterObject());

		BoundSql third = source.getBoundSql(bob);
		assertNotNull(third);
		assertEquals(first.getSql(), third.getSql());
		assertEquals(List.of("name"), properties(third));
		assertSame(bob, third.getParameterObject());
		assertNotSame(first, third);
		assertSame("后续调用不能覆盖先前 BoundSql 的参数", alice, first.getParameterObject());
	}

	private static SqlNode queryTree() {
		return new MixedSqlNode(List.of(
			new StaticTextSqlNode("  SELECT name FROM users  "),
			new StaticTextSqlNode("\n  "),
			new IfSqlNode(new SimpleExpressionEvaluator("name != null"),
				new StaticTextSqlNode("WHERE name = #{name}")),
			new StaticTextSqlNode("ORDER BY id")
		));
	}

	private static List<String> properties(BoundSql boundSql) {
		return boundSql.getParameterMappings().stream()
			.map(ParameterMapping::getProperty).toList();
	}

	private static User user(String name, Integer age) {
		User user = new User();
		user.setName(name);
		user.setAge(age);
		return user;
	}
}
