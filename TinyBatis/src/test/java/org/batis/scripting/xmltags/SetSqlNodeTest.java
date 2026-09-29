package org.batis.scripting.xmltags;

import java.util.List;

import org.batis.entity.User;
import org.batis.mapping.BoundSql;
import org.batis.mapping.ParameterMapping;
import org.batis.mapping.SqlSource;
import org.dom4j.DocumentHelper;
import org.junit.Test;

import static org.junit.Assert.*;

public class SetSqlNodeTest {

	@Test
	public void changingFieldsProducesMatchingSqlAndOrderedParameters() throws Exception {
		SqlSource source = source("""
			<if test="name != null">name = #{name},</if>
			<if test="age != null">age = #{age},</if>
			""");
		User parameter = new User();
		parameter.setId(1L);
		parameter.setName("Alice");
		parameter.setAge(25);
		assertSql(source, parameter, "UPDATE users set name = ?, age = ? WHERE id = ?", "name", "age", "id");
		parameter.setName(null);
		assertSql(source, parameter, "UPDATE users set age = ? WHERE id = ?", "age", "id");
		parameter.setAge(null);
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> source.getBoundSql(parameter));
		assertEquals("No fields to update.", error.getMessage());
		parameter.setName("Bob");
		assertSql(source, parameter, "UPDATE users set name = ? WHERE id = ?", "name", "id");
	}

	@Test
	public void emptyWhitespaceAndCommentOnlySetAreRejected() throws Exception {
		for (String contents : List.of("", " \n\t ", "<!-- no assignments -->")) {
			SqlSource source = source(contents);
			IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> source.getBoundSql(new User()));
			assertEquals("No fields to update.", error.getMessage());
		}
	}

	@Test
	public void trailingWhitespaceAndOptionalCommaProduceSameSql() throws Exception {
		for (String contents : List.of("name = #{name}", "name = #{name}, \n\t",
			"<![CDATA[name = #{name},]]>")) {
			assertSql(source(contents), new User(), "UPDATE users set name = ? WHERE id = ?", "name", "id");
		}
	}

	@Test
	public void commasInsideAssignmentsArePreserved() throws Exception {
		assertSql(source("name = CONCAT(#{name}, ','), age = #{age},"), new User(),
			"UPDATE users set name = CONCAT(?, ','), age = ? WHERE id = ?", "name", "age", "id");
	}

	private static SqlSource source(String contents) throws Exception {
		String xml = "<update>UPDATE users<set>" + contents + "</set>WHERE id = #{id}</update>";
		return new XMLScriptBuilder().parseScriptNode(DocumentHelper.parseText(xml).getRootElement());
	}

	private static void assertSql(SqlSource source, User parameter, String expected, String... properties) {
		BoundSql sql = source.getBoundSql(parameter);
		assertEquals(expected, sql.getSql());
		assertEquals(List.of(properties), sql.getParameterMappings().stream()
			.map(ParameterMapping::getProperty).toList());
		assertSame(parameter, sql.getParameterObject());
	}
}
