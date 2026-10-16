package org.batis.executor;

import org.batis.exception.PersistenceException;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.batis.mapping.MappedStatement;
import org.batis.mapping.SqlCommandType;
import org.batis.session.Configuration;
import org.batis.transaction.jdbc.JdbcTransaction;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

/** 验证执行组件拆分后，成功和异常路径都及时释放 JDBC 资源。 */
public class ExecutorResourceLifecycleTest {

	private Connection connection;
	private SimpleExecutor executor;
	private PreparedStatement lastStatement;
	private ResultSet lastResultSet;
	private final List<String> closeEvents = new ArrayList<>();

	@Before
	public void setUp() throws Exception {
		JdbcDataSource dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:resource_lifecycle_" + UUID.randomUUID());
		connection = dataSource.getConnection();
		try (Statement statement = connection.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, age INT)");
			statement.executeUpdate("INSERT INTO users VALUES (1, 20), (2, NULL)");
		}
		connection.setAutoCommit(false);
		Connection trackedConnection = (Connection) Proxy.newProxyInstance(
			Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
			(proxy, method, args) -> {
				Object result = invoke(connection, method, args);
				if (method.getName().equals("prepareStatement")) {
					lastStatement = (PreparedStatement) result;
					return trackStatement(lastStatement);
				}
				return result;
			});
		executor = new SimpleExecutor(new Configuration(), new JdbcTransaction(trackedConnection));
	}

	@After
	public void tearDown() throws Exception {
		try {
			if (executor != null) {
				executor.close(true);
			}
		} finally {
			if (connection != null) {
				connection.close();
			}
		}
	}

	@Test
	public void queryClosesResultSetBeforeStatementAndKeepsConnectionOpen() throws Exception {
		List<Integer> result = executor.query(select(Integer.class), Map.of("id", 1L));
		assertEquals(List.of(20), result);
		assertQueryResourcesClosed();
	}

	@Test
	public void emptyQueryAlsoClosesBothResources() throws Exception {
		assertTrue(executor.query(select(Integer.class), Map.of("id", 999L)).isEmpty());
		assertQueryResourcesClosed();
	}

	@Test
	public void mappingFailureClosesBothResourcesAndPreservesCause() throws Exception {
		RuntimeException error = assertThrows(RuntimeException.class,
			() -> executor.query(select(int.class), Map.of("id", 2L)));
		assertTrue(error.getCause() instanceof IllegalArgumentException);
		assertTrue(error.getCause().getMessage().contains("SQL NULL"));
		assertQueryResourcesClosed();
	}

	@Test
	public void updateClosesStatementAndLeavesCommitToTransaction() throws Exception {
		assertEquals(1, executor.update(update(), Map.of("id", 1L, "age", 35)));
		assertStatementClosed();
		assertEquals(35, readAge());
		executor.rollback(true);
		assertEquals(20, readAge());
	}

	@Test
	public void updateSqlFailureClosesStatementAndPreservesCause() throws Exception {
		MappedStatement insert = new MappedStatement("users.insert",
			"INSERT INTO users VALUES (#{id}, #{age})", null, SqlCommandType.INSERT);
		PersistenceException error = assertThrows(PersistenceException.class,
			() -> executor.update(insert, Map.of("id", 1L, "age", 30)));
		assertTrue(error.getCause() instanceof SQLException);
		assertEquals("23505", ((SQLException) error.getCause()).getSQLState());
		assertStatementClosed();
	}

	@Test
	public void updateParameterFailureDoesNotCreateStatement() throws Exception {
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> executor.update(update(), Map.of("id", 1L)));
		assertTrue(error.getMessage().contains("age"));
		assertNull(lastStatement);
		assertTrue(closeEvents.isEmpty());
		assertFalse(connection.isClosed());
		assertEquals(20, readAge());
	}

	@Test
	public void queryParameterFailureDoesNotCreateJdbcResources() throws Exception {
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> executor.query(select(Integer.class), Map.of()));
		assertTrue(error.getMessage().contains("id"));
		assertNull(lastResultSet);
		assertNull(lastStatement);
		assertTrue(closeEvents.isEmpty());
		assertFalse(connection.isClosed());
	}

	private MappedStatement select(Class<?> resultType) {
		return new MappedStatement("users.age", "SELECT age FROM users WHERE id = #{id}",
			resultType, SqlCommandType.SELECT);
	}

	private MappedStatement update() {
		return new MappedStatement("users.updateAge",
			"UPDATE users SET age = #{age} WHERE id = #{id}", null, SqlCommandType.UPDATE);
	}

	private int readAge() throws SQLException {
		try (Statement statement = connection.createStatement();
			 ResultSet rows = statement.executeQuery("SELECT age FROM users WHERE id = 1")) {
			assertTrue(rows.next());
			return rows.getInt(1);
		}
	}

	private void assertStatementClosed() throws SQLException {
		assertNotNull(lastStatement);
		assertTrue(lastStatement.isClosed());
		assertEquals(List.of("statement"), closeEvents);
		assertFalse("单条 SQL 结束不能关闭事务连接", connection.isClosed());
	}

	private void assertQueryResourcesClosed() throws SQLException {
		assertNotNull(lastResultSet);
		assertTrue(lastResultSet.isClosed());
		assertTrue(lastStatement.isClosed());
		// 检查显式关闭顺序，避免 Statement 隐式关闭 ResultSet 掩盖 Handler 的遗漏。
		assertEquals(List.of("resultSet", "statement"), closeEvents);
		assertFalse("单条 SQL 结束不能关闭事务连接", connection.isClosed());
	}

	private PreparedStatement trackStatement(PreparedStatement delegate) {
		return (PreparedStatement) Proxy.newProxyInstance(
			PreparedStatement.class.getClassLoader(), new Class<?>[]{PreparedStatement.class},
			(proxy, method, args) -> {
				Object result = invoke(delegate, method, args);
				if (method.getName().equals("close")) {
					closeEvents.add("statement");
				} else if (method.getName().equals("executeQuery")) {
					lastResultSet = (ResultSet) result;
					return trackResultSet(lastResultSet);
				}
				return result;
			});
	}

	private ResultSet trackResultSet(ResultSet delegate) {
		return (ResultSet) Proxy.newProxyInstance(
			ResultSet.class.getClassLoader(), new Class<?>[]{ResultSet.class},
			(proxy, method, args) -> {
				Object result = invoke(delegate, method, args);
				if (method.getName().equals("close")) {
					closeEvents.add("resultSet");
				}
				return result;
			});
	}

	private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
		try {
			return method.invoke(target, args);
		} catch (InvocationTargetException e) {
			throw e.getCause();
		}
	}
}
