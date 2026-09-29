package org.batis.scripting.xmltags;

import java.util.List;

import org.batis.entity.User;
import org.batis.mapping.BoundSql;
import org.batis.mapping.ParameterMapping;
import org.batis.mapping.SqlSource;
import org.dom4j.DocumentHelper;
import org.junit.Test;

import static org.junit.Assert.*;

public class WhereSqlNodeTest {

	@Test
	public void emptyAndWhitespaceOnlyWhereDoNotAddKeyword() throws Exception {
		for (String contents : List.of("", " \n\t ", "<!-- no conditions -->")) {
			BoundSql sql = source(contents).getBoundSql(null);
			assertEquals("SELECT name FROM users ORDER BY id", sql.getSql());
			assertTrue(sql.getParameterMappings().isEmpty());
		}
	}

	@Test
	public void optionalConditionsGenerateOnlyMatchingSqlAndParameters() throws Exception {
		SqlSource source = source("""
			<if test="name != null">AND name = #{name}</if>
			<if test="age != null">AND age >= #{age}</if>
			""");
		// 同一棵节点树反复执行，覆盖双条件、无条件和两种单条件。
		assertSql(source, user("Alice", 20),
			"SELECT name FROM users where name = ? AND age >= ? ORDER BY id", "name", "age");
		assertSql(source, user(null, null), "SELECT name FROM users ORDER BY id");
		assertSql(source, user("Alice", null),
			"SELECT name FROM users where name = ? ORDER BY id", "name");
		assertSql(source, user(null, 20),
			"SELECT name FROM users where age >= ? ORDER BY id", "age");
	}

	@Test
	public void leadingConnectorsIgnoreCaseAndAcceptWhitespace() throws Exception {
		for (String prefix : List.of("AND ", "and\t", "aNd\n", "OR ", "or\t", "Or\n")) {
			assertSql(source(prefix + "name = #{name}"), user("Alice", null),
				"SELECT name FROM users where name = ? ORDER BY id", "name");
		}
	}

	@Test
	public void plainConditionsAndIdentifierPrefixesArePreserved() throws Exception {
		for (String property : List.of("name", "order_id", "android")) {
			assertEquals("SELECT name FROM users where " + property + " = 1 ORDER BY id",
				source(property + " = 1").getBoundSql(null).getSql());
		}
		assertSql(source("OR name = #{name} OR age >= #{age}"), user("Alice", 20),
			"SELECT name FROM users where name = ? OR age >= ? ORDER BY id", "name", "age");
	}

	@Test
	public void nestedIfCanLeaveWhereEmptyOrProduceCdataCondition() throws Exception {
		SqlSource source = source("""
			<if test="name != null">
			  <if test="age != null"><![CDATA[AND age < #{age}]]></if>
			</if>
			""");
		assertSql(source, user(null, 25), "SELECT name FROM users ORDER BY id");
		assertSql(source, user("Alice", null), "SELECT name FROM users ORDER BY id");
		assertSql(source, user("Alice", 25),
			"SELECT name FROM users where age < ? ORDER BY id", "age");
	}

	private static SqlSource source(String contents) throws Exception {
		String xml = "<select>SELECT name FROM users<where>" + contents + "</where>ORDER BY id</select>";
		return new XMLScriptBuilder().parseScriptNode(DocumentHelper.parseText(xml).getRootElement());
	}

	private static void assertSql(SqlSource source, User parameter, String expected, String... properties) {
		BoundSql sql = source.getBoundSql(parameter);
		assertEquals(expected, sql.getSql());
		assertEquals(List.of(properties), sql.getParameterMappings().stream()
			.map(ParameterMapping::getProperty).toList());
		assertSame(parameter, sql.getParameterObject());
	}

	private static User user(String name, Integer age) {
		User user = new User();
		user.setName(name);
		user.setAge(age);
		return user;
	}
}
