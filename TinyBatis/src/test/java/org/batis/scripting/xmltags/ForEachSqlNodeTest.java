package org.batis.scripting.xmltags;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.batis.entity.User;
import org.batis.mapping.BoundSql;
import org.batis.mapping.SqlSource;
import org.dom4j.DocumentHelper;
import org.junit.Test;

import static org.junit.Assert.*;

public class ForEachSqlNodeTest {

	private static final String LOOP = """
		<foreach collection="ids" item="item" open="(" separator="," close=")">#{item}</foreach>
		""";

	@Test
	public void wherePreservesLoopValuesAndOriginalParameters() throws Exception {
		SqlSource source = source("SELECT id FROM users <where>AND id IN " + LOOP
			+ " AND age >= #{age}</where> ORDER BY id");
		Map<String, Object> parameter = Map.of("ids", List.of(10L, 20L), "age", 18);
		BoundSql sql = source.getBoundSql(parameter);
		assertEquals("SELECT id FROM users where id IN (?,?) AND age >= ? ORDER BY id", sql.getSql());
		assertEquals(Arrays.asList(10L, 20L, 18), values(sql));
		assertEquals(2, sql.getAdditionalParameters().size());
		assertSame(parameter, sql.getParameterObject());
		assertEquals(Map.of("ids", List.of(10L, 20L), "age", 18), parameter);
	}

	@Test
	public void repeatedItemAndSiblingLoopsKeepTheirOwnValues() throws Exception {
		SqlSource source = source("""
			SELECT <foreach collection="ids" item="item" separator=",">COALESCE(#{ item }, #{item})</foreach>
			, <foreach collection="others" item="item" separator=",">#{item}</foreach>
			""");
		BoundSql sql = source.getBoundSql(Map.of("ids", List.of(10, 20), "others", List.of(30, 40)));
		assertEquals("SELECT COALESCE(?, ?),COALESCE(?, ?) , ?,?", sql.getSql());
		assertEquals(List.of(10, 10, 20, 20, 30, 40), values(sql));
		assertEquals(4, sql.getAdditionalParameters().size());
	}

	@Test
	public void nullElementsAndRepeatedCallsDoNotLoseOrReuseValues() throws Exception {
		SqlSource source = source("SELECT id FROM users WHERE id IN " + LOOP);
		List<Long> ids = new ArrayList<>(Arrays.asList(10L, null, 20L));
		BoundSql first = source.getBoundSql(Map.of("ids", ids));
		assertEquals(Arrays.asList(10L, null, 20L), values(first));
		assertTrue(first.getAdditionalParameters().containsValue(null));
		ids.set(0, 99L);
		BoundSql second = source.getBoundSql(Map.of("ids", List.of(30L)));
		assertEquals("SELECT id FROM users WHERE id IN (?)", second.getSql());
		assertEquals(List.of(30L), values(second));
		assertEquals(Arrays.asList(10L, null, 20L), values(first));
		assertThrows(UnsupportedOperationException.class,
			() -> first.getAdditionalParameters().put("extra", 1));
	}

	@Test
	public void emptyNullAndNonListCollectionsFailExplicitly() throws Exception {
		SqlSource source = source(LOOP);
		IllegalArgumentException empty = assertThrows(IllegalArgumentException.class,
			() -> source.getBoundSql(Map.of("ids", List.of())));
		assertEquals("foreach collection must not be empty: ids", empty.getMessage());
		for (Object invalid : Arrays.asList(null, "10,20", 10)) {
			IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> source.getBoundSql(Collections.singletonMap("ids", invalid)));
			assertEquals("foreach requires a List: ids", error.getMessage());
		}
	}

	@Test
	public void complexElementsAndNestedTagsAreRejected() throws Exception {
		SqlSource source = source(LOOP);
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> source.getBoundSql(Map.of("ids", List.of(new User()))));
		assertEquals("foreach currently supports simple values only", error.getMessage());
		assertThrows(IllegalArgumentException.class, () -> source("""
			<foreach collection="ids" item="item"><if test="item != null">#{item}</if></foreach>
			"""));
	}

	@Test
	public void falseIfSkipsLoopAndDoesNotCreateAdditionalParameters() throws Exception {
		SqlSource source = source("SELECT id FROM users <if test='enabled == true'>WHERE id IN " + LOOP + "</if>");
		BoundSql sql = source.getBoundSql(Map.of("enabled", false, "ids", List.of()));
		assertEquals("SELECT id FROM users", sql.getSql());
		assertTrue(sql.getAdditionalParameters().isEmpty());
		assertTrue(sql.getParameterMappings().isEmpty());
	}

	@Test
	public void setChildContextAlsoPreservesLoopBindings() throws Exception {
		BoundSql sql = source("""
			UPDATE users <set>age = COALESCE(
			<foreach collection="ages" item="age" separator=",">#{age}</foreach>
			),</set> WHERE id = #{id}
			""").getBoundSql(Map.of("ages", Arrays.asList(null, 25), "id", 1L));
		assertEquals("UPDATE users set age = COALESCE( ?,? ) WHERE id = ?", sql.getSql());
		assertEquals(Arrays.asList(null, 25, 1L), values(sql));
	}

	private static SqlSource source(String body) throws Exception {
		return new XMLScriptBuilder().parseScriptNode(
			DocumentHelper.parseText("<select>" + body + "</select>").getRootElement());
	}

	private static List<Object> values(BoundSql sql) {
		List<Object> values = new ArrayList<>();
		for (var mapping : sql.getParameterMappings()) {
			String property = mapping.getProperty();
			if (sql.getAdditionalParameters().containsKey(property)) {
				values.add(sql.getAdditionalParameters().get(property));
			} else {
				values.add(((Map<?, ?>) sql.getParameterObject()).get(property));
			}
		}
		return values;
	}
}
