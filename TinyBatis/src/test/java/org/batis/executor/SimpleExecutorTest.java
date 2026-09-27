package org.batis.executor;

import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import org.batis.entity.User;
import org.batis.mapping.MappedStatement;
import org.batis.session.Configuration;
import org.batis.transaction.jdbc.JdbcTransaction;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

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
			SimpleExecutor executor = new SimpleExecutor(configuration, new JdbcTransaction(dataSource));
			try {
				// H2 默认将列名转成大写，使用带引号的别名匹配 User 的字段名。
				MappedStatement mappedStatement = new MappedStatement(
					"org.batis.example.UserMapper.selectByMinAge",
					"SELECT id AS \"id\", name AS \"name\", age AS \"age\" FROM users WHERE age >= #{age} ORDER BY id",
					User.class
				);

				// 一次查询返回两行，验证执行器遍历结果集并为每行创建独立对象。
				User condition = new User();
				condition.setAge(20);
				List<User> users = executor.query(mappedStatement, condition);
				assertEquals(2, users.size());
				User user = users.get(0);
				assertNotNull(user);
				assertEquals(Long.valueOf(1L), user.getId());
				assertEquals("Alice", user.getName());
				assertEquals(Integer.valueOf(20), user.getAge());

				User anotherUser = users.get(1);
				assertNotNull(anotherUser);
				assertEquals(Long.valueOf(2L), anotherUser.getId());
				assertEquals("Bob", anotherUser.getName());
				assertEquals(Integer.valueOf(25), anotherUser.getAge());
				assertNotSame(user, anotherUser);
				assertEquals("Alice", user.getName());

				// 提高年龄下限，只返回 Bob，验证查询参数确实参与筛选。
				condition.setAge(25);
				List<User> filteredUsers = executor.query(mappedStatement, condition);
				assertEquals(1, filteredUsers.size());
				assertEquals(Long.valueOf(2L), filteredUsers.get(0).getId());
				assertEquals("Bob", filteredUsers.get(0).getName());
				assertEquals(Integer.valueOf(25), filteredUsers.get(0).getAge());
				assertNotSame(anotherUser, filteredUsers.get(0));

				condition.setAge(30);
				assertTrue(executor.query(mappedStatement, condition).isEmpty());
			} finally {
				executor.close(true);
			}
		}
	}

}
