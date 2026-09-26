package org.batis.binding;

import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import org.batis.entity.User;
import org.batis.executor.SimpleExecutor;
import org.batis.mapping.MappedStatement;
import org.batis.session.Configuration;
import org.batis.session.SqlSession;
import org.batis.session.defaults.DefaultSqlSession;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

public class MapperProxyTest {

	public interface TestUserMapper {
		User selectOne(Long id);
		User findByName(String name);
		User findFirst();
		User findWithoutMapping(Long id);
		List<User> findAll();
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
		configuration.addMappedStatement(new MappedStatement(
			namespace + ".selectOne", selectSql + " WHERE id = ?", User.class));
		configuration.addMappedStatement(new MappedStatement(
			namespace + ".findByName", selectSql + " WHERE name = ?", User.class));
		configuration.addMappedStatement(new MappedStatement(
			namespace + ".findFirst", selectSql + " ORDER BY id LIMIT 1", User.class));
		// 注册有效 SQL，让 findAll 的失败来自返回类型校验，而非缺失映射。
		configuration.addMappedStatement(new MappedStatement(
			namespace + ".findAll", selectSql + " ORDER BY id", User.class));

		sqlSession = new DefaultSqlSession(configuration, new SimpleExecutor(configuration));
	}

	@After
	public void tearDown() throws Exception {
		if (connection != null) {
			connection.close();
		}
	}

	@Test
	public void testSelectOneThroughMapper() {
		// getMapper → 注册表 → 代理工厂 → MapperProxy → MapperMethod → SqlSession → JDBC。
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		User alice = mapper.selectOne(1L);
		assertUser(alice, 1L, "Alice", 20);

		User bob = mapper.selectOne(2L);
		assertUser(bob, 2L, "Bob", 25);
		assertNotSame(alice, bob);
		assertUser(alice, 1L, "Alice", 20);
		assertNull(mapper.selectOne(999L));
	}

	@Test
	public void testDifferentMethodsExecuteTheirOwnSql() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		assertUser(mapper.selectOne(2L), 2L, "Bob", 25);
		assertUser(mapper.findByName("Alice"), 1L, "Alice", 20);
		assertNull(mapper.findByName("Unknown"));
	}

	@Test
	public void testQueryWithoutArguments() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		assertUser(mapper.findFirst(), 1L, "Alice", 20);
	}

	@Test
	public void testRepeatedMapperCallReadsUpdatedData() throws Exception {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		User before = mapper.selectOne(1L);
		assertUser(before, 1L, "Alice", 20);

		// 改变真实数据库内容，再通过同一个代理方法查询。
		try (Statement statement = connection.createStatement()) {
			assertEquals(1, statement.executeUpdate("UPDATE users SET age = 21 WHERE id = 1"));
		}

		User after = mapper.selectOne(1L);
		assertUser(after, 1L, "Alice", 21);
		assertNotSame(before, after);
		assertUser(before, 1L, "Alice", 20);
	}

	@Test
	public void testMissingMappingIsReportedByMapperMethod() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		// 接口已注册，但这个方法没有对应 SQL；SqlCommand 应给出明确错误。
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> mapper.findWithoutMapping(1L));
		assertTrue(error.getMessage().contains(
			TestUserMapper.class.getName() + ".findWithoutMapping"));

		// 失败后，已配置的方法仍能正常执行 SQL。
		assertUser(mapper.selectOne(2L), 2L, "Bob", 25);
	}

	@Test
	public void testCollectionReturnTypeIsRejectedByMapperMethod() {
		TestUserMapper mapper = sqlSession.getMapper(TestUserMapper.class);
		// 当前 MapperMethod 仅支持单对象返回，不能把查询结果强转成 List。
		UnsupportedOperationException error = assertThrows(UnsupportedOperationException.class,
			() -> mapper.findAll());
		assertTrue(error.getMessage().contains("single object"));
		assertUser(mapper.findFirst(), 1L, "Alice", 20);
	}

	private static void assertUser(User user, Long id, String name, Integer age) {
		assertNotNull(user);
		assertEquals(id, user.getId());
		assertEquals(name, user.getName());
		assertEquals(age, user.getAge());
	}
}
