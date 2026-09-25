package org.batis.binding;

import java.sql.Connection;
import java.sql.Statement;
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
		// getMapper → 注册表 → 代理工厂 → MapperProxy → SqlSession → JDBC。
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

	private static void assertUser(User user, Long id, String name, Integer age) {
		assertNotNull(user);
		assertEquals(id, user.getId());
		assertEquals(name, user.getName());
		assertEquals(age, user.getAge());
	}
}
