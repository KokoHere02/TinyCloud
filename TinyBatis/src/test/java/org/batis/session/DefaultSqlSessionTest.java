package org.batis.session;

import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;

import org.batis.entity.User;
import org.batis.example.UserMapper;
import org.batis.executor.SimpleExecutor;
import org.batis.mapping.MappedStatement;
import org.batis.session.defaults.DefaultSqlSession;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * @author hch
 * @date 2026/9/25
 */
public class DefaultSqlSessionTest {

	@Test
	public void testGetMapperSelectOne() throws Exception {
		JdbcDataSource dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:mapper_session_" + UUID.randomUUID());

		try (Connection connection = dataSource.getConnection();
			 Statement statement = connection.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50), age INT)");
			statement.executeUpdate("INSERT INTO users (id, name, age) VALUES (1, 'Alice', 20), (2, 'Bob', 25)");

			Configuration configuration = new Configuration();
			configuration.setDataSource(dataSource);
			configuration.addMapper(UserMapper.class);
			// 标识必须与代理生成的“接口全限定名 + 方法名”一致。
			configuration.addMappedStatement(new MappedStatement(
				UserMapper.class.getName() + ".selectOne",
				"SELECT id AS \"id\", name AS \"name\", age AS \"age\" FROM users WHERE id = ?",
				User.class
			));

			SqlSession sqlSession = new DefaultSqlSession(configuration, new SimpleExecutor(configuration));
			UserMapper mapper = sqlSession.getMapper(UserMapper.class);
			assertTrue(java.lang.reflect.Proxy.isProxyClass(mapper.getClass()));

			// 接口调用进入 MapperProxy，再转交给 SqlSession.selectOne。
			User user = mapper.selectOne(2L);
			assertNotNull(user);
			assertEquals(Long.valueOf(2L), user.getId());
			assertEquals("Bob", user.getName());
			assertEquals(Integer.valueOf(25), user.getAge());
			assertNull(mapper.selectOne(999L));
		}
	}

	@Test
	public void testSqlSession() throws Exception {
		JdbcDataSource dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:sql_session_" + UUID.randomUUID());

		// 保持连接打开，确保查询期间内存数据库一直存在。
		try (Connection connection = dataSource.getConnection();
			 Statement statement = connection.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50), age INT)");
			statement.executeUpdate("INSERT INTO users (id, name, age) VALUES (1, 'Alice', 20), (2, 'Bob', 25)");

			Configuration configuration = new Configuration();
			configuration.setDataSource(dataSource);
			configuration.addMapper(UserMapper.class);

			// 先注册 SQL，SqlSession 再通过 statementId 查找对应的 MappedStatement。
			String statementId = UserMapper.class.getName() + ".selectOne";
			configuration.addMappedStatement(new MappedStatement(
				statementId,
				// 使用 ? 接收 Mapper 方法的参数；带引号的别名用于匹配 User 字段名。
				"SELECT id AS \"id\", name AS \"name\", age AS \"age\" FROM users WHERE id = ?",
				User.class
			));

			SqlSession sqlSession = new DefaultSqlSession(configuration, new SimpleExecutor(configuration));
			UserMapper mapper = sqlSession.getMapper(UserMapper.class);
			User user = mapper.selectOne(2L);
//			User user = sqlSession.selectOne(statementId, 2L);

			assertNotNull(user);
			assertEquals(Long.valueOf(2L), user.getId());
			assertEquals("Bob", user.getName());
			assertEquals(Integer.valueOf(25), user.getAge());
		}
	}

}
