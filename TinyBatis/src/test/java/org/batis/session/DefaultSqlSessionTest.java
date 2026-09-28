package org.batis.session;

import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;

import org.batis.entity.User;
import org.batis.example.UserMapper;
import org.batis.mapping.MappedStatement;
import org.batis.mapping.SqlCommandType;
import org.batis.session.defaults.DefaultSqlSessionFactory;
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
			configuration.addMappedStatement(selectStatement(
				UserMapper.class.getName() + ".selectOne",
				"SELECT id AS \"id\", name AS \"name\", age AS \"age\" FROM users WHERE id = #{id}",
				User.class
			));

			try (SqlSession sqlSession = new DefaultSqlSessionFactory(configuration).openSession()) {
				UserMapper mapper = sqlSession.getMapper(UserMapper.class);
				assertTrue(java.lang.reflect.Proxy.isProxyClass(mapper.getClass()));

				// 接口调用进入 MapperProxy，再转交给 SqlSession.selectOne。
				User condition = new User();
				condition.setId(2L);
				User user = mapper.selectOne(condition);
				assertNotNull(user);
				assertEquals(Long.valueOf(2L), user.getId());
				assertEquals("Bob", user.getName());
				assertEquals(Integer.valueOf(25), user.getAge());
				condition.setId(999L);
				assertNull(mapper.selectOne(condition));
			}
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
			configuration.addMappedStatement(selectStatement(
				statementId,
				// 使用 #{id} 读取参数对象的 id 属性；带引号的别名用于匹配 User 字段名。
				"SELECT id AS \"id\", name AS \"name\", age AS \"age\" FROM users WHERE id = #{id}",
				User.class
			));

			try (SqlSession sqlSession = new DefaultSqlSessionFactory(configuration).openSession()) {
				UserMapper mapper = sqlSession.getMapper(UserMapper.class);
				User condition = new User();
				condition.setId(2L);
				User user = mapper.selectOne(condition);
				// 也可以直接调用 sqlSession.selectOne(statementId, condition)。

				assertNotNull(user);
				assertEquals(Long.valueOf(2L), user.getId());
				assertEquals("Bob", user.getName());
				assertEquals(Integer.valueOf(25), user.getAge());
			}
		}
	}

	private static MappedStatement selectStatement(String id, String sql, Class<?> resultType) {
		MappedStatement statement = new MappedStatement(id, sql, resultType);
		statement.setSqlCommandType(SqlCommandType.SELECT);
		return statement;
	}
}
