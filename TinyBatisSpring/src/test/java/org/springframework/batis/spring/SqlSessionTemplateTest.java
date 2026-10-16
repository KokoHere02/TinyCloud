package org.springframework.batis.spring;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.batis.annotations.Delete;
import org.batis.annotations.Insert;
import org.batis.annotations.Param;
import org.batis.annotations.Select;
import org.batis.annotations.Update;
import org.batis.datasource.UnpooledDataSource;
import org.batis.session.Configuration;
import org.batis.mapping.MappedStatement;
import org.batis.mapping.SqlCommandType;
import org.batis.session.defaults.DefaultSqlSessionFactory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.batis.mapper.MapperFactoryBean;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.UncategorizedSQLException;

import static org.junit.Assert.*;

public class SqlSessionTemplateTest {

	public interface UserMapper {
		@Select("SELECT name FROM users WHERE id = #{id}")
		String findName(@Param("id") long id);

		@Select("SELECT name FROM users ORDER BY id")
		List<String> findAll();

		@Insert("INSERT INTO users (id, name) VALUES (#{id}, #{name})")
		int insert(@Param("id") long id, @Param("name") String name);

		@Update("UPDATE users SET name = #{name} WHERE id = #{id}")
		int rename(@Param("id") long id, @Param("name") String name);

		@Delete("DELETE FROM users WHERE id = #{id}")
		int deleteById(@Param("id") long id);

		@Delete("DELETE FROM users")
		int deleteAll();
	}

	private Connection observer;
	private TrackingDataSource dataSource;
	private DefaultSqlSessionFactory factory;
	private SqlSessionTemplate template;

	@Before
	public void setUp() throws Exception {
		String url = "jdbc:h2:mem:template_" + UUID.randomUUID();
		// Keep the database alive and observe committed data on a separate connection.
		observer = DriverManager.getConnection(url);
		try (Statement statement = observer.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50))");
			statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice'), (2, 'Bob')");
		}
		dataSource = new TrackingDataSource(url);
		Configuration configuration = new Configuration();
		configuration.setDataSource(dataSource);
		configuration.addMapper(UserMapper.class);
		factory = new DefaultSqlSessionFactory(configuration);
		template = new SqlSessionTemplate(factory);
	}

	@After
	public void tearDown() throws Exception {
		try {
			if (dataSource != null) {
				for (Connection connection : dataSource.connections) {
					connection.close();
				}
			}
		} finally {
			if (observer != null) {
				observer.close();
			}
		}
	}

	@Test
	public void insertAndUpdateAreCommittedBeforeReturning() throws Exception {
		assertEquals(1, template.insert(id("insert"), Map.of("id", 3L, "name", "Carol")));
		assertEquals("Carol", committedName(3));
		assertConnectionsClosed(1);
		assertEquals(1, template.update(id("rename"), Map.of("id", 3L, "name", "Clara")));
		assertEquals("Clara", committedName(3));
		assertConnectionsClosed(2);
		assertEquals(2, dataSource.commits);
	}

	@Test
	public void parameterizedDeleteOnlyRemovesMatchingRow() throws Exception {
		assertEquals(1, template.delete(id("deleteById"), Map.of("id", 1L)));
		assertNull(committedName(1));
		assertEquals("Bob", committedName(2));
		assertConnectionsClosed(1);
	}

	@Test
	public void deleteWithoutParametersCommitsAllRows() throws Exception {
		assertEquals(2, template.delete(id("deleteAll")));
		assertNull(committedName(1));
		assertNull(committedName(2));
		assertConnectionsClosed(1);
	}

	@Test
	public void queriesCloseConnectionsAndDoNotReuseStaleCache() throws Exception {
		assertEquals("Alice", template.selectOne(id("findName"), Map.of("id", 1L)));
		assertConnectionsClosed(1);
		try (Statement statement = observer.createStatement()) {
			statement.executeUpdate("UPDATE users SET name = 'Ann' WHERE id = 1");
		}
		assertEquals("Ann", template.selectOne(id("findName"), Map.of("id", 1L)));
		assertEquals(List.of("Ann", "Bob"), template.selectList(id("findAll"), null));
		assertConnectionsClosed(3);
	}

	@Test
	public void factoryBeanMapperCanBeReusedAcrossIndependentCalls() throws Exception {
		MapperFactoryBean<UserMapper> bean = new MapperFactoryBean<>(UserMapper.class);
		bean.setSqlSessionFactory(factory);
		bean.afterPropertiesSet();
		UserMapper mapper = bean.getObject();
		assertConnectionsClosed(0);
		assertEquals(1, mapper.insert(3, "Carol"));
		assertEquals("Carol", committedName(3));
		assertConnectionsClosed(1);
		assertEquals("Carol", mapper.findName(3));
		assertConnectionsClosed(2);
		assertEquals(1, mapper.deleteById(3));
		assertNull(committedName(3));
		assertConnectionsClosed(3);
	}

	@Test
	public void sqlFailureIsUnwrappedRolledBackAndDoesNotUndoEarlierCall() throws Exception {
		UserMapper mapper = template.getMapper(UserMapper.class);
		assertEquals(1, mapper.insert(3, "Carol"));
		DuplicateKeyException error = assertThrows(DuplicateKeyException.class, () -> mapper.insert(1, "Duplicate"));
		Throwable cause = error;
		while (cause.getCause() != null) {
			cause = cause.getCause();
		}
		assertTrue(cause instanceof SQLException);
		assertEquals("23505", ((SQLException) cause).getSQLState());
		assertEquals("Alice", committedName(1));
		assertEquals("Carol", committedName(3));
		assertEquals(1, dataSource.rollbacks);
		assertConnectionsClosed(2);
		assertEquals("Alice", mapper.findName(1));
		assertConnectionsClosed(3);
	}

	@Test
	public void badSqlIsTranslatedWithStatementContextAndOriginalCause() throws Exception {
		factory.getConfiguration().addMappedStatement(new MappedStatement(
			"missingTable", "SELECT name FROM missing_users", String.class, SqlCommandType.SELECT));
		BadSqlGrammarException error = assertThrows(BadSqlGrammarException.class,
			() -> template.selectOne("missingTable"));
		assertTrue(error.getMessage().contains("missingTable"));
		assertTrue(error.getMessage().contains("SELECT name FROM missing_users"));
		assertTrue(error.getCause() instanceof SQLException);
		assertConnectionsClosed(1);
	}

	@Test
	public void nonNullViolationIsNotClassifiedAsDuplicateKey() throws Exception {
		factory.getConfiguration().addMappedStatement(new MappedStatement(
			"nullKey", "INSERT INTO users (id, name) VALUES (NULL, 'Invalid')", null, SqlCommandType.INSERT));
		DataIntegrityViolationException error = assertThrows(DataIntegrityViolationException.class,
			() -> template.insert("nullKey", null));
		assertEquals(DataIntegrityViolationException.class, error.getClass());
		assertEquals("23502", ((SQLException) error.getCause()).getSQLState());
		assertEquals(1, dataSource.rollbacks);
		assertConnectionsClosed(1);
	}

	@Test
	public void sqlTimeoutIsTranslatedAndConnectionIsClosed() throws Exception {
		dataSource.statementFailure = new SQLTimeoutException("Injected SQL timeout");
		QueryTimeoutException error = assertThrows(QueryTimeoutException.class,
			() -> template.getMapper(UserMapper.class).findName(1));
		assertSame(dataSource.statementFailure, error.getCause());
		assertConnectionsClosed(1);
	}

	@Test
	public void missingStatementKeepsItsArgumentException() throws Exception {
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
			() -> template.selectOne("not.registered"));
		assertTrue(error.getMessage().contains("not.registered"));
		assertConnectionsClosed(0);
	}

	@Test
	public void commitFailureRollsBackExecutedWriteAndClosesConnection() throws Exception {
		// Fail before the physical commit, after the INSERT has executed successfully.
		dataSource.commitFailure = new SQLException("Injected commit failure");
		UncategorizedSQLException error = assertThrows(UncategorizedSQLException.class,
			() -> template.insert(id("insert"), Map.of("id", 3L, "name", "Carol")));
		assertSame(dataSource.commitFailure, error.getCause());
		assertEquals(1, dataSource.rollbacks);
		assertNull(committedName(3));
		assertConnectionsClosed(1);
	}

	@Test
	public void manualLifecycleOperationsAreRejectedWithoutOpeningConnections() throws Exception {
		assertThrows(UnsupportedOperationException.class, () -> template.commit());
		assertThrows(UnsupportedOperationException.class, () -> template.commit(true));
		assertThrows(UnsupportedOperationException.class, () -> template.rollback());
		assertThrows(UnsupportedOperationException.class, () -> template.rollback(true));
		assertThrows(UnsupportedOperationException.class, () -> template.close());
		assertThrows(UnsupportedOperationException.class, () -> template.clearLocalCache());
		assertConnectionsClosed(0);
	}

	@Test
	public void sqlFailureIsPreservedWhenClosingAlsoFails() throws Exception {
		dataSource.closeFailure = new SQLException("Injected close failure");
		RuntimeException error = assertThrows(RuntimeException.class,
			() -> template.insert(id("insert"), Map.of("id", 1L, "name", "Duplicate")));
		Throwable cause = error;
		while (cause.getCause() != null) {
			cause = cause.getCause();
		}
		assertTrue(cause instanceof SQLException);
		assertEquals("23505", ((SQLException) cause).getSQLState());
		assertEquals(1, error.getSuppressed().length);
		assertSame(dataSource.closeFailure, error.getSuppressed()[0].getCause());
		assertEquals("Alice", committedName(1));
		assertConnectionsClosed(1);
	}

	@Test
	public void commitFailureIsPreservedWhenClosingAlsoFails() throws Exception {
		dataSource.commitFailure = new SQLException("Injected commit failure");
		dataSource.closeFailure = new SQLException("Injected close failure");
		RuntimeException error = assertThrows(RuntimeException.class,
			() -> template.insert(id("insert"), Map.of("id", 3L, "name", "Carol")));
		assertSame(dataSource.commitFailure, error.getCause());
		assertEquals(1, error.getSuppressed().length);
		assertSame(dataSource.closeFailure, error.getSuppressed()[0].getCause());
		assertNull(committedName(3));
		assertConnectionsClosed(1);
	}

	@Test
	public void closeFailureIsPropagatedWhenOperationSucceeds() throws Exception {
		dataSource.closeFailure = new SQLException("Injected close failure");
		RuntimeException error = assertThrows(RuntimeException.class,
			() -> template.insert(id("insert"), Map.of("id", 3L, "name", "Carol")));
		assertSame(dataSource.closeFailure, error.getCause());
		assertEquals(0, error.getSuppressed().length);
		assertEquals("Carol", committedName(3));
		assertConnectionsClosed(1);
	}

	private static String id(String method) {
		return UserMapper.class.getName() + "." + method;
	}

	private String committedName(long id) throws SQLException {
		try (var statement = observer.prepareStatement("SELECT name FROM users WHERE id = ?")) {
			statement.setLong(1, id);
			try (ResultSet result = statement.executeQuery()) {
				return result.next() ? result.getString(1) : null;
			}
		}
	}

	private void assertConnectionsClosed(int expectedCount) throws SQLException {
		assertEquals(expectedCount, dataSource.connections.size());
		for (Connection connection : dataSource.connections) {
			assertTrue("Template must release every acquired JDBC connection", connection.isClosed());
		}
	}

	private static class TrackingDataSource extends UnpooledDataSource {
		private final List<Connection> connections = new ArrayList<>();
		private int commits;
		private int rollbacks;
		private SQLException commitFailure;
		private SQLException closeFailure;
		private SQLException statementFailure;

		TrackingDataSource(String url) {
			super("org.h2.Driver", url);
		}

		@Override
		public Connection getConnection() throws SQLException {
			Connection connection = super.getConnection();
			connections.add(connection);
			return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
				new Class<?>[]{Connection.class}, (proxy, method, args) -> {
					if (method.getName().equals("prepareStatement") && statementFailure != null) {
						throw statementFailure;
					}
					if (method.getName().equals("close") && closeFailure != null) {
						connection.close();
						throw closeFailure;
					}
					if (method.getName().equals("commit")) {
						if (commitFailure != null) {
							throw commitFailure;
						}
						commits++;
					} else if (method.getName().equals("rollback")) {
						rollbacks++;
					}
					try {
						return method.invoke(connection, args);
					} catch (InvocationTargetException error) {
						throw error.getTargetException();
					}
				});
		}
	}
}
