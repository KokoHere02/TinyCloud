package org.batis.executor;

import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;

import org.batis.entity.User;
import org.batis.mapping.MappedStatement;
import org.batis.session.Configuration;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;

/**
 * @author hch
 * @date 2026/9/25
 */
public class SimpleExecutorTest {

	@Test
	public void testQuery() throws Exception {
		JdbcDataSource dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:simple_executor_" + UUID.randomUUID());

		// 保持初始化连接打开，让执行器的新连接可以访问同一个内存数据库。
		try (Connection connection = dataSource.getConnection();
			 Statement statement = connection.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50), age INT)");
			statement.executeUpdate("INSERT INTO users (id, name, age) VALUES (1, 'Alice', 20), (2, 'Bob', 25)");

			Configuration configuration = new Configuration();
			configuration.setDataSource(dataSource);
			SimpleExecutor executor = new SimpleExecutor(configuration);

			// H2 默认将列名转成大写，使用带引号的别名匹配 User 的字段名。
			MappedStatement mappedStatement = new MappedStatement(
				"org.batis.example.UserMapper.selectById",
				"SELECT id AS \"id\", name AS \"name\", age AS \"age\" FROM users WHERE id = ?",
				User.class
			);

			User user = executor.query(mappedStatement, 1L);
			assertNotNull(user);
			assertEquals(Long.valueOf(1L), user.getId());
			assertEquals("Alice", user.getName());
			assertEquals(Integer.valueOf(20), user.getAge());

			// 换一个参数查询，确认返回独立对象，且不会覆盖上一次的结果。
			User anotherUser = executor.query(mappedStatement, 2L);
			assertNotNull(anotherUser);
			assertEquals(Long.valueOf(2L), anotherUser.getId());
			assertEquals("Bob", anotherUser.getName());
			assertEquals(Integer.valueOf(25), anotherUser.getAge());
			assertNotSame(user, anotherUser);
			assertEquals("Alice", user.getName());

			assertNull(executor.query(mappedStatement, 999L));
		}
	}

}
