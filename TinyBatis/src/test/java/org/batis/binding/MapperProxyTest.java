package org.batis.binding;

import java.sql.Connection;
import java.sql.Statement;
import java.lang.reflect.Parameter;
import java.util.List;
import java.util.UUID;

import org.batis.entity.User;
import org.batis.annotations.Param;
import org.batis.mapping.MappedStatement;
import org.batis.mapping.SqlCommandType;
import org.batis.session.Configuration;
import org.batis.session.SqlSession;
import org.batis.session.defaults.DefaultSqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

public class MapperProxyTest {

	public interface TestUserMapper {
		User selectOne(User condition);
		User findByName(User condition);
		User findFirst();
		User findWithoutMapping(User condition);
		List<User> findAll();
		List<User> findByCondition(User condition);
		List<User> findByOptionalName(User condition);
		List<User> findByMissingProperty(User condition);
		User findByAnnotatedId(@Param("id") Long id);
		List<User> findByNamedArguments(@Param("pattern") String name, @Param("minAge") Integer age);
		List<User> findByNullableName(@Param("name") String name, @Param("minAge") Integer age);
		List<User> findByUnnamedArguments(String pattern, Integer minAge);
		List<User> findByDuplicateNames(@Param("name") String first, @Param("name") String second);
	}

	private Connection connection;
	private SqlSession sqlSession;

	@Before
	public void setUp() throws Exception {
		JdbcDataSource dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:mapper_proxy_" + UUID.randomUUID());
		// 保持连接打开，让执行器的新连接能访问同一个内存数据库。
		connection = dataSource.getConnection();
		try (Statement statement = connection.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50), age INT)");
			statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice', 20), (2, 'Bob', 25)");
		}

		Configuration configuration = new Configuration();
		configuration.setDataSource(dataSource);
		configuration.addMapper(TestUserMapper.class);

		// 每个接口方法对应一条真实 SQL；别名大小写与 User 字段一致。
		String selectSql = "SELECT id AS \"id\", name AS \"name\", age AS \"age\" FROM users";
		String namespace = TestUserMapper.class.getName();
		configuration.addMappedStatement(selectStatement(
			namespace + ".selectOne", selectSql + " WHERE id = #{id}", User.class));
		configuration.addMappedStatement(selectStatement(
			namespace + ".findByName", selectSql + " WHERE name = #{name}", User.class));
		configuration.addMappedStatement(selectStatement(
			namespace + ".findFirst", selectSql + " ORDER BY id LIMIT 1", User.class));
		// 按 id 排序，验证集合查询的顺序和每一行的对象映射。
		configuration.addMappedStatement(selectStatement(
			namespace + ".findAll", selectSql + " ORDER BY id", User.class));
		// 属性在 SQL 中的顺序不必与 Java 类字段声明顺序一致。
		configuration.addMappedStatement(selectStatement(
			namespace + ".findByCondition",
			selectSql + " WHERE age >= #{age} AND name LIKE #{name} ORDER BY id", User.class));
		configuration.addMappedStatement(selectStatement(
			namespace + ".findByOptionalName",
			selectSql + " WHERE (CAST(#{name} AS VARCHAR) IS NULL OR name = #{name}) ORDER BY id",
			User.class));
		configuration.addMappedStatement(selectStatement(
			namespace + ".findByMissingProperty", selectSql + " WHERE age >= #{minAge}", User.class));
		configuration.addMappedStatement(selectStatement(
			namespace + ".findByAnnotatedId", selectSql + " WHERE id = #{id}", User.class));
		// SQL 先绑定 age，再绑定 name，与方法实参的顺序相反。
		configuration.addMappedStatement(selectStatement(
			namespace + ".findByNamedArguments",
			selectSql + " WHERE age >= #{minAge} AND name LIKE #{pattern} ORDER BY id", User.class));
		configuration.addMappedStatement(selectStatement(
			namespace + ".findByNullableName",
			selectSql + " WHERE age >= #{minAge} AND (CAST(#{name} AS VARCHAR) IS NULL OR name = #{name}) ORDER BY id",
			User.class));
		// 开启 -parameters 时使用真实参数名，否则遵循当前的 param0、param1 规则。
		Parameter[] parameters = TestUserMapper.class
			.getMethod("findByUnnamedArguments", String.class, Integer.class).getParameters();
		String firstName = parameters[0].isNamePresent() ? parameters[0].getName() : "param0";
		String secondName = parameters[1].isNamePresent() ? parameters[1].getName() : "param1";
		configuration.addMappedStatement(selectStatement(
			namespace + ".findByUnnamedArguments",
			selectSql + " WHERE age >= #{" + secondName + "} AND name LIKE #{" + firstName + "} ORDER BY id",
			User.class));
		// 提供有效映射，让失败明确来自重复参数名校验。
		configuration.addMappedStatement(selectStatement(
			namespace + ".findByDuplicateNames", selectSql + " WHERE name = #{name}", User.class));

		sqlSession = new DefaultSqlSessionFactory(configuration).openSession();
	}

	@After
	public void tearDown() throws Exception {
		try {
			if (sqlSession != null) {
				sqlSession.close();
			}
		} finally {
			if (connection != null) {
				connection.close();
			}
		}
	}

	@Test
	public void testSelectOneThroughMapper() {
		// getMapper → 注册表 → 代理工厂 → MapperProxy → MapperMethod → SqlSession → JDBC。
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		User alice = mapper.selectOne(condition(1L, null, null));
		assertUser(alice, 1L, "Alice", 20);

		User bob = mapper.selectOne(condition(2L, null, null));
		assertUser(bob, 2L, "Bob", 25);
		assertNotSame(alice, bob);
		assertUser(alice, 1L, "Alice", 20);
		assertNull(mapper.selectOne(condition(999L, null, null)));
	}

	@Test
	public void testDifferentMethodsExecuteTheirOwnSql() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		assertUser(mapper.selectOne(condition(2L, null, null)), 2L, "Bob", 25);
		assertUser(mapper.findByName(condition(null, "Alice", null)), 1L, "Alice", 20);
		assertNull(mapper.findByName(condition(null, "Unknown", null)));
	}

	@Test
	public void testQueryWithoutArguments() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		assertUser(mapper.findFirst(), 1L, "Alice", 20);
	}

	@Test
	public void testRepeatedMapperCallRefreshesAfterClearingLocalCache() throws Exception {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		User before = mapper.selectOne(condition(1L, null, null));
		assertUser(before, 1L, "Alice", 20);

		// 改变真实数据库内容，再通过同一个代理方法查询。
		try (Statement statement = connection.createStatement()) {
			assertEquals(1, statement.executeUpdate("UPDATE users SET age = 21 WHERE id = 1"));
		}

		assertSame(before, mapper.selectOne(condition(1L, null, null)));
		sqlSession.clearLocalCache();
		User after = mapper.selectOne(condition(1L, null, null));
		assertUser(after, 1L, "Alice", 21);
		assertNotSame(before, after);
		assertUser(before, 1L, "Alice", 20);
	}

	@Test
	public void testMissingMappingIsReportedByMapperMethod() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		// 接口已注册，但这个方法没有对应 SQL；SqlCommand 应给出明确错误。
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> mapper.findWithoutMapping(condition(1L, null, null)));
		assertTrue(error.getMessage().contains(
			TestUserMapper.class.getName() + ".findWithoutMapping"));

		// 失败后，已配置的方法仍能正常执行 SQL。
		assertUser(mapper.selectOne(condition(2L, null, null)), 2L, "Bob", 25);
	}

	@Test
	public void testSelectListThroughMapper() throws Exception {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		List<User> users = mapper.findAll();
		assertEquals(2, users.size());
		assertUser(users.get(0), 1L, "Alice", 20);
		assertUser(users.get(1), 2L, "Bob", 25);
		assertNotSame(users.get(0), users.get(1));

		// 清空当前测试的内存表后，集合查询应返回空 List。
		try (Statement statement = connection.createStatement()) {
			assertEquals(2, statement.executeUpdate("DELETE FROM users"));
		}
		sqlSession.clearLocalCache();
		assertTrue(mapper.findAll().isEmpty());
	}

	@Test
	public void testMultipleBeanPropertiesThroughMapper() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		User query = condition(null, "%", 20);
		List<User> users = mapper.findByCondition(query);
		assertEquals(2, users.size());
		assertUser(users.get(0), 1L, "Alice", 20);
		assertUser(users.get(1), 2L, "Bob", 25);
		assertNotSame(users.get(0), users.get(1));

		query.setName("Alice");
		users = mapper.findByCondition(query);
		assertEquals(1, users.size());
		assertUser(users.get(0), 1L, "Alice", 20);
		query.setAge(21);
		assertTrue(mapper.findByCondition(query).isEmpty());
	}

	@Test
	public void testRepeatedPropertyBindsEveryPlaceholder() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		List<User> users = mapper.findByOptionalName(condition(null, "Bob", null));
		assertEquals(1, users.size());
		assertUser(users.get(0), 2L, "Bob", 25);
		assertTrue(mapper.findByOptionalName(condition(null, "Unknown", null)).isEmpty());
	}

	@Test
	public void testNullBeanPropertyIsBoundAsSqlNull() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		List<User> users = mapper.findByOptionalName(condition(null, null, null));
		assertEquals(2, users.size());
		assertUser(users.get(0), 1L, "Alice", 20);
		assertUser(users.get(1), 2L, "Bob", 25);
	}

	@Test
	public void testMissingBeanPropertyReportsItsName() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		// User 有 age，但没有 minAge，应该给出属性错误，而不是静默绑定 null。
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> mapper.findByMissingProperty(condition(null, null, 20)));
		assertTrue(error.getMessage().contains("minAge"));
		assertUser(mapper.findFirst(), 1L, "Alice", 20);
	}

	@Test
	public void testSingleAnnotatedParameterExecutesSql() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		assertUser(mapper.findByAnnotatedId(2L), 2L, "Bob", 25);
		assertNull(mapper.findByAnnotatedId(999L));
	}

	@Test
	public void testAnnotatedArgumentsBindByNameInsteadOfPosition() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		List<User> users = mapper.findByNamedArguments("%", 20);
		assertEquals(2, users.size());
		assertUser(users.get(0), 1L, "Alice", 20);
		assertUser(users.get(1), 2L, "Bob", 25);

		users = mapper.findByNamedArguments("Alice", 20);
		assertEquals(1, users.size());
		assertUser(users.get(0), 1L, "Alice", 20);
		assertTrue(mapper.findByNamedArguments("Alice", 21).isEmpty());
	}

	@Test
	public void testAnnotatedParameterCanAppearTwiceInSql() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		List<User> users = mapper.findByNullableName("Bob", 20);
		assertEquals(1, users.size());
		assertUser(users.get(0), 2L, "Bob", 25);
		assertTrue(mapper.findByNullableName("Unknown", 20).isEmpty());
	}

	@Test
	public void testAnnotatedNullArgumentIsPreserved() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		List<User> users = mapper.findByNullableName(null, 20);
		assertEquals(2, users.size());
		assertUser(users.get(0), 1L, "Alice", 20);
		assertUser(users.get(1), 2L, "Bob", 25);
		users = mapper.findByNullableName(null, 25);
		assertEquals(1, users.size());
		assertUser(users.get(0), 2L, "Bob", 25);
	}

	@Test
	public void testUnannotatedArgumentsExecuteSql() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		List<User> users = mapper.findByUnnamedArguments("%", 20);
		assertEquals(2, users.size());
		assertUser(users.get(0), 1L, "Alice", 20);
		assertUser(users.get(1), 2L, "Bob", 25);
		users = mapper.findByUnnamedArguments("Bob", 25);
		assertEquals(1, users.size());
		assertUser(users.get(0), 2L, "Bob", 25);
		assertTrue(mapper.findByUnnamedArguments("Bob", 26).isEmpty());
	}

	@Test
	public void testDuplicateAnnotationNamesAreRejected() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> mapper.findByDuplicateNames("Alice", "Bob"));
		assertTrue(error.getMessage().contains("Duplicate parameter name:name"));
		assertTrue(error.getMessage().contains("findByDuplicateNames"));
		// 异常不影响其他方法的正常查询。
		assertUser(mapper.findByAnnotatedId(1L), 1L, "Alice", 20);
	}

	private static User condition(Long id, String name, Integer age) {
		User condition = new User();
		condition.setId(id);
		condition.setName(name);
		condition.setAge(age);
		return condition;
	}

	private static void assertUser(User user, Long id, String name, Integer age) {
		assertNotNull(user);
		assertEquals(id, user.getId());
		assertEquals(name, user.getName());
		assertEquals(age, user.getAge());
	}
	private static MappedStatement selectStatement(String id, String sql, Class<?> resultType) {
		MappedStatement statement = new MappedStatement(id, sql, resultType);
		statement.setSqlCommandType(SqlCommandType.SELECT);
		return statement;
	}
}
