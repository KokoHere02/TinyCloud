package org.batis.builder.xml;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import org.batis.builder.StaticSqlSource;
import org.batis.annotations.Param;
import org.batis.entity.User;
import org.batis.mapping.BoundSql;
import org.batis.mapping.ParameterMapping;
import org.batis.mapping.SqlSource;
import org.batis.scripting.xmltags.DynamicSqlSource;
import org.batis.session.Configuration;
import org.batis.session.SqlSession;
import org.batis.session.defaults.DefaultSqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

/** 使用当前支持的 POJO 参数，验证 XML 到 JDBC 的完整 if 执行流程。 */
public class XMLDynamicIfTest {

	public interface IfMapper {
		List<String> find(User condition);
		List<String> nested(User condition);
		List<String> all();
		List<String> findWithWhere(User condition);
		int updateWithSet(User user);
		User findById(Long id);
		List<Long> findIds(@Param("ids") List<Long> ids, @Param("age") Integer age);
		List<Long> combineIds(@Param("ids") List<Long> ids, @Param("others") List<Long> others);
		List<String> findByLiterals(@Param("name") String name, @Param("age") Integer age,
			@Param("enabled") Boolean enabled);
	}

	private Connection keeper;
	private Configuration configuration;

	@Before
	public void setUp() throws Exception {
		JdbcDataSource dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:dynamic_if_" + UUID.randomUUID());
		keeper = dataSource.getConnection();
		try (Statement statement = keeper.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50), age INT)");
			statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice', 20), (2, 'Bob', 25), (3, 'Alice', 30)");
		}
		configuration = new Configuration();
		configuration.setDataSource(dataSource);
		String xml = """
			<mapper namespace="%s">
			  <select id="find" resultType="java.lang.String">
			    SELECT name FROM users WHERE 1 = 1
			    <if test="name != null">AND name = #{name}</if>
			    <!-- 条件之间的注释不能进入 SQL -->
			    <if test="age != null"><![CDATA[AND age >= #{age}]]></if>
			    ORDER BY id
			  </select>
			  <select id="nested" resultType="java.lang.String">
			    SELECT name FROM users WHERE 1 = 1
			    <if test="age != null">
			      <![CDATA[AND age >= #{age}]]>
			      <if test="name != null">AND name = #{name}</if>
			    </if>
			    <if test="name == null">AND name = 'Bob'</if>
			    ORDER BY id
			  </select>
			  <select id="all" resultType="java.lang.String">SELECT name FROM users ORDER BY id</select>
			  <select id="findWithWhere" resultType="java.lang.String">
			    SELECT name FROM users
			    <where>
			      <if test="name != null">AND name = #{name}</if>
			      <if test="age != null">AND age >= #{age}</if>
			    </where>
			    ORDER BY id
			  </select>
			  <update id="updateWithSet">
			    UPDATE users
			    <set>
			      <if test="name != null">name = #{name},</if>
			      <if test="age != null">age = #{age},</if>
			    </set>
			    WHERE id = #{id}
			  </update>
			  <select id="findById" resultType="org.batis.entity.User">
			    SELECT id AS "id", name AS "name", age AS "age" FROM users WHERE id = #{id}
			  </select>
			  <select id="findByLiterals" resultType="java.lang.String">
			    SELECT name FROM users
			    <where>
			      <if test="name != null">
			        <if test="name != ''">AND name = #{name}</if>
			      </if>
			      <if test="age >= 18">
			        <if test="age &lt; 30">AND age >= #{age}</if>
			      </if>
			      <if test="enabled == false">AND 1 = 0</if>
			    </where>
			    ORDER BY id
			  </select>
			  <select id="findIds" resultType="java.lang.Long">
			    SELECT id FROM users
			    <where>
			      AND id IN <foreach collection="ids" item="item" open="(" separator="," close=")">#{item}</foreach>
			      <if test="age != null">AND age >= #{age}</if>
			    </where>
			    ORDER BY id
			  </select>
			  <select id="combineIds" resultType="java.lang.Long">
			    SELECT id FROM users
			    <where>
			      AND id IN <foreach collection="ids" item="item" open="(" separator="," close=")">#{item}</foreach>
			      OR id IN <foreach collection="others" item="item" open="(" separator="," close=")">#{item}</foreach>
			    </where>
			    ORDER BY id
			  </select>
			</mapper>
			""".formatted(IfMapper.class.getName());
		try (ByteArrayInputStream input = new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))) {
			new XMLMapperBuilder(configuration, input).parse();
		}
	}

	@After
	public void tearDown() throws Exception {
		if (keeper != null) {
			keeper.close();
		}
	}

	@Test
	public void xmlChoosesSourceAndPreservesSqlAndParameterOrder() {
		SqlSource source = source("find");
		assertTrue(source instanceof DynamicSqlSource);
		assertTrue(source("all") instanceof StaticSqlSource);
		User parameter = user("Alice", 25);
		BoundSql both = source.getBoundSql(parameter);
		assertEquals("SELECT name FROM users WHERE 1 = 1 AND name = ? AND age >= ? ORDER BY id", both.getSql());
		assertEquals(List.of("name", "age"), properties(both));
		assertSame(parameter, both.getParameterObject());

		BoundSql ageOnly = source.getBoundSql(user(null, 25));
		assertEquals("SELECT name FROM users WHERE 1 = 1 AND age >= ? ORDER BY id", ageOnly.getSql());
		assertEquals(List.of("age"), properties(ageOnly));
		BoundSql neither = source.getBoundSql(user(null, null));
		assertEquals("SELECT name FROM users WHERE 1 = 1 ORDER BY id", neither.getSql());
		assertTrue(neither.getParameterMappings().isEmpty());
	}

	@Test
	public void mapperExecutesChangingConditionsWithoutStaleSqlOrParameters() {
		try (SqlSession session = new DefaultSqlSessionFactory(configuration).openSession()) {
			IfMapper mapper = session.getMapper(IfMapper.class);
			User condition = user("Alice", 25);
			assertEquals(List.of("Alice"), mapper.find(condition));
			condition.setName(null);
			assertEquals(List.of("Bob", "Alice"), mapper.find(condition));
			condition.setAge(null);
			assertEquals(List.of("Alice", "Bob", "Alice"), mapper.find(condition));
			condition.setName("Bob");
			assertEquals(List.of("Bob"), mapper.find(condition));
			condition.setName("' OR 1=1 --");
			assertTrue(mapper.find(condition).isEmpty());
			assertEquals(List.of("Alice", "Bob", "Alice"), mapper.all());
		}
	}

	@Test
	public void nestedIfAndNullEqualityExecuteThroughMapper() {
		try (SqlSession session = new DefaultSqlSessionFactory(configuration).openSession()) {
			IfMapper mapper = session.getMapper(IfMapper.class);
			assertEquals(List.of("Alice"), mapper.nested(user("Alice", 25)));
			// 父条件不成立，内部 name 条件也应跳过。
			assertEquals(List.of("Alice", "Bob", "Alice"), mapper.nested(user("Alice", null)));
			assertEquals(List.of("Bob"), mapper.nested(user(null, 25)));
			assertTrue(mapper.nested(user(null, 30)).isEmpty());
		}
	}

	@Test
	public void whereExecutesAllConditionCombinationsThroughMapper() {
		try (SqlSession session = new DefaultSqlSessionFactory(configuration).openSession()) {
			IfMapper mapper = session.getMapper(IfMapper.class);
			User condition = user("Alice", 25);
			assertEquals(List.of("Alice"), mapper.findWithWhere(condition));
			condition.setName(null);
			assertEquals(List.of("Bob", "Alice"), mapper.findWithWhere(condition));
			condition.setAge(null);
			assertEquals(List.of("Alice", "Bob", "Alice"), mapper.findWithWhere(condition));
			condition.setName("Alice");
			assertEquals(List.of("Alice", "Alice"), mapper.findWithWhere(condition));
			condition.setAge(40);
			assertTrue(mapper.findWithWhere(condition).isEmpty());
		}
	}

	@Test
	public void setUpdatesOnlySuppliedFieldsAndCommits() {
		try (SqlSession session = new DefaultSqlSessionFactory(configuration).openSession()) {
			IfMapper mapper = session.getMapper(IfMapper.class);
			User parameter = user("Renamed", null);
			parameter.setId(1L);
			assertEquals(1, mapper.updateWithSet(parameter));
			assertUser(mapper.findById(1L), "Renamed", 20);
			parameter.setName(null);
			parameter.setAge(35);
			assertEquals(1, mapper.updateWithSet(parameter));
			assertUser(mapper.findById(1L), "Renamed", 35);
			parameter.setName("Both");
			parameter.setAge(40);
			assertEquals(1, mapper.updateWithSet(parameter));
			assertUser(mapper.findById(1L), "Both", 40);
			assertUser(mapper.findById(2L), "Bob", 25);
			parameter.setId(999L);
			assertEquals(0, mapper.updateWithSet(parameter));
			session.commit();
		}
		try (SqlSession session = new DefaultSqlSessionFactory(configuration).openSession()) {
			assertUser(session.getMapper(IfMapper.class).findById(1L), "Both", 40);
		}
	}

	@Test
	public void emptySetFailsWithoutChangingRowsAndValidUpdateCanRollback() {
		try (SqlSession session = new DefaultSqlSessionFactory(configuration).openSession()) {
			IfMapper mapper = session.getMapper(IfMapper.class);
			User parameter = user(null, null);
			parameter.setId(1L);
			RuntimeException error = assertThrows(RuntimeException.class, () -> mapper.updateWithSet(parameter));
			assertTrue(error.getCause() instanceof IllegalArgumentException);
			assertEquals("No fields to update.", error.getCause().getMessage());
			assertUser(mapper.findById(1L), "Alice", 20);
			parameter.setAge(99);
			assertEquals(1, mapper.updateWithSet(parameter));
			assertUser(mapper.findById(1L), "Alice", 99);
			session.rollback();
			assertUser(mapper.findById(1L), "Alice", 20);
		}
	}

	private static void assertUser(User user, String name, int age) {
		assertNotNull(user);
		assertEquals(name, user.getName());
		assertEquals(Integer.valueOf(age), user.getAge());
	}

	@Test
	public void literalComparisonsUseNamedMapperParametersInXml() {
		try (SqlSession session = new DefaultSqlSessionFactory(configuration).openSession()) {
			IfMapper mapper = session.getMapper(IfMapper.class);
			assertEquals(List.of("Alice"), mapper.findByLiterals("Alice", 25, true));
			assertEquals(List.of("Bob", "Alice"), mapper.findByLiterals("", 25, true));
			assertEquals(List.of("Alice", "Bob", "Alice"), mapper.findByLiterals(null, null, true));
			assertEquals(List.of("Alice", "Alice"), mapper.findByLiterals("Alice", 30, true));
			assertTrue(mapper.findByLiterals(null, null, false).isEmpty());
		}
	}

	@Test
	public void foreachBindsDistinctValuesNullsAndOrdinaryParametersThroughJdbc() {
		try (SqlSession session = new DefaultSqlSessionFactory(configuration).openSession()) {
			IfMapper mapper = session.getMapper(IfMapper.class);
			assertEquals(List.of(1L, 3L), mapper.findIds(List.of(1L, 3L), null));
			assertEquals(List.of(3L), mapper.findIds(List.of(1L, 3L), 25));
			assertEquals(List.of(2L), mapper.findIds(List.of(2L), null));
			assertEquals(List.of(1L, 3L), mapper.findIds(java.util.Arrays.asList(1L, null, 3L), null));
			assertTrue(mapper.findIds(List.of(999L), null).isEmpty());
			IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> mapper.findIds(List.of(), null));
			assertEquals("foreach collection must not be empty: ids", error.getMessage());
			assertEquals(List.of(1L), mapper.findIds(List.of(1L), null));
		}
	}

	@Test
	public void siblingForeachLoopsDoNotOverwriteEachOthersJdbcValues() {
		try (SqlSession session = new DefaultSqlSessionFactory(configuration).openSession()) {
			IfMapper mapper = session.getMapper(IfMapper.class);
			assertEquals(List.of(1L, 2L, 3L), mapper.combineIds(List.of(1L, 2L), List.of(3L)));
			assertEquals(List.of(2L, 3L), mapper.combineIds(List.of(3L), List.of(2L)));
		}
	}

	private SqlSource source(String method) {
		return configuration.getMappedStatement(IfMapper.class.getName() + "." + method).getSqlSource();
	}

	private static List<String> properties(BoundSql sql) {
		return sql.getParameterMappings().stream().map(ParameterMapping::getProperty).toList();
	}

	private static User user(String name, Integer age) {
		User user = new User();
		user.setName(name);
		user.setAge(age);
		return user;
	}
}
