package org.springframework.batis.transaction;

import org.springframework.dao.DuplicateKeyException;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.batis.datasource.UnpooledDataSource;
import org.batis.session.Configuration;
import org.batis.session.SqlSessionFactory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.batis.mapper.MapperFactoryBean;
import org.springframework.batis.spring.SqlSessionFactoryBean;
import org.springframework.batis.spring.SqlSessionTemplateTest.UserMapper;
import org.springframework.jdbc.datasource.ConnectionHolder;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.Assert.*;

public class SpringManagedTransactionIntegrationTest {
	private Connection observer;
	private TrackingDataSource dataSource;
	private DataSourceTransactionManager manager;
	private SqlSessionFactory factory;
	private UserMapper mapper;

	@Before
	public void setUp() throws Exception {
		String url = "jdbc:h2:mem:spring_managed_" + UUID.randomUUID();
		// This independent connection keeps the database alive and observes committed data only.
		observer = DriverManager.getConnection(url);
		try (var statement = observer.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50))");
			statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice')");
		}
		dataSource = new TrackingDataSource(url);
		manager = new DataSourceTransactionManager(dataSource);
		SqlSessionFactoryBean factoryBean = new SqlSessionFactoryBean();
		factoryBean.setDataSource(dataSource);
		factoryBean.setConfiguration(new Configuration());
		factory = factoryBean.getObject();
		MapperFactoryBean<UserMapper> mapperBean = new MapperFactoryBean<>(UserMapper.class);
		mapperBean.setSqlSessionFactory(factory);
		mapperBean.afterPropertiesSet();
		mapper = mapperBean.getObject();
	}

	@After
	public void tearDown() throws Exception {
		try {
			if (dataSource != null) {
				TransactionSynchronizationManager.unbindResourceIfPossible(dataSource);
				for (Connection connection : dataSource.connections) {
					connection.close();
				}
			}
		} finally {
			if (observer != null) observer.close();
		}
	}

	@Test
	public void factoryBeanInstallsSpringFactoryAndTransactionAcquiresConnectionLazily() throws Exception {
		assertTrue(factory.getConfiguration().getTransactionFactory() instanceof SpringManagedTransactionFactory);
		var transaction = factory.getConfiguration().getTransactionFactory().newTransaction(dataSource, false);
		assertTrue(transaction instanceof SpringManagedTransaction);
		transaction.commit();
		transaction.rollback();
		transaction.close();
		assertTrue(dataSource.connections.isEmpty());
	}

	@Test
	public void mapperWritesShareConnectionAndRemainInvisibleUntilOuterCommit() throws Exception {
		TransactionStatus status = manager.getTransaction();
		ConnectionHolder holder = holder();
		Connection connection = holder.getConnection();
		assertEquals(1, mapper.insert(2, "Bob"));
		assertManagedConnectionRetained(holder, connection);
		assertEquals(1, mapper.rename(1, "Ann"));
		assertEquals("Bob", mapper.findName(2));
		assertEquals("Ann", mapper.findName(1));
		assertManagedConnectionRetained(holder, connection);
		assertNull(committedName(2));
		assertEquals("Alice", committedName(1));
		manager.commit(status);
		assertEquals("Bob", committedName(2));
		assertEquals("Ann", committedName(1));
		assertEquals(1, dataSource.commits);
		assertReleased(status, 1);
	}

	@Test
	public void outerRollbackUndoesAllMapperCallsAndNextTransactionUsesNewConnection() throws Exception {
		TransactionStatus status = manager.getTransaction();
		assertEquals(1, mapper.insert(2, "Bob"));
		assertEquals(1, mapper.rename(1, "Ann"));
		manager.rollback(status);
		assertNull(committedName(2));
		assertEquals("Alice", committedName(1));
		assertEquals(1, dataSource.rollbacks);
		assertReleased(status, 1);

		TransactionStatus next = manager.getTransaction();
		assertEquals(1, mapper.insert(3, "Carol"));
		manager.commit(next);
		assertEquals("Carol", committedName(3));
		assertReleased(next, 2);
	}

	@Test
	public void mapperSqlFailureLeavesRollbackToOuterTransaction() throws Exception {
		TransactionStatus status = manager.getTransaction();
		ConnectionHolder holder = holder();
		Connection connection = holder.getConnection();
		assertEquals(1, mapper.insert(2, "Bob"));
		DuplicateKeyException error = assertThrows(DuplicateKeyException.class, () -> mapper.insert(1, "Duplicate"));
		Throwable cause = error;
		while (cause.getCause() != null) cause = cause.getCause();
		assertTrue(cause instanceof SQLException);
		assertEquals("23505", ((SQLException) cause).getSQLState());
		assertManagedConnectionRetained(holder, connection);
		// The caller supplies the transaction boundary and handles the propagated failure.
		manager.rollback(status);
		assertNull(committedName(2));
		assertEquals("Alice", committedName(1));
		assertEquals(1, dataSource.rollbacks);
		assertReleased(status, 1);
	}

	@Test
	public void participatingRollbackPreventsOuterCommitOfMapperWrites() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		assertEquals(1, mapper.insert(2, "Bob"));
		TransactionStatus inner = manager.getTransaction();
		assertFalse(inner.isNewTransaction());
		assertEquals(1, mapper.rename(1, "Ann"));
		manager.rollback(inner);
		assertTrue(outer.isRollbackOnly());
		assertEquals(0, dataSource.rollbacks);
		assertFalse(holder().getConnection().isClosed());
		assertThrows(UnexpectedRollbackException.class, () -> manager.commit(outer));
		assertEquals("Alice", committedName(1));
		assertNull(committedName(2));
		assertReleased(outer, 1);
	}

	@Test
	public void withoutOuterTransactionAutoCommitWritesPersistAndConnectionsClose() throws Exception {
		assertEquals(1, mapper.insert(2, "Bob"));
		assertEquals("Bob", committedName(2));
		assertConnectionsClosed(1);
		assertEquals("Bob", mapper.findName(2));
		assertConnectionsClosed(2);
		assertThrows(RuntimeException.class, () -> mapper.insert(1, "Duplicate"));
		assertConnectionsClosed(3);
		assertEquals(0, dataSource.commits);
		assertEquals(0, dataSource.rollbacks);
		assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
	}

	@Test
	public void withoutOuterTransactionManualCommitConnectionsAreCommittedByTemplate() throws Exception {
		dataSource.autoCommit = false;
		assertEquals(1, mapper.insert(2, "Bob"));
		assertEquals("Bob", committedName(2));
		assertEquals(1, dataSource.commits);
		assertConnectionsClosed(1);
		assertThrows(RuntimeException.class, () -> mapper.insert(1, "Duplicate"));
		assertEquals(1, dataSource.rollbacks);
		assertConnectionsClosed(2);
		assertEquals("Bob", committedName(2));
	}

	@Test
	public void standaloneTransactionRollsBackItsOwnConnection() throws Exception {
		dataSource.autoCommit = false;
		SpringManagedTransaction transaction = new SpringManagedTransaction(dataSource);
		try {
			Connection connection = transaction.getConnection();
			assertSame(connection, transaction.getConnection());
			assertFalse(DataSourceUtils.isConnectionTransactional(connection, dataSource));
			try (var statement = connection.createStatement()) {
				statement.executeUpdate("INSERT INTO users VALUES (2, 'Bob')");
			}
			assertNull(committedName(2));
			transaction.rollback();
			try (var statement = connection.createStatement();
				var result = statement.executeQuery("SELECT COUNT(*) FROM users WHERE id = 2")) {
				result.next();
				assertEquals(0, result.getInt(1));
			}
		} finally {
			transaction.close();
		}
		assertEquals(1, dataSource.rollbacks);
		assertNull(committedName(2));
		assertConnectionsClosed(1);
	}

	@Test
	public void managedTransactionCommitRollbackAndCloseDoNotEndOuterTransaction() throws Exception {
		TransactionStatus status = manager.getTransaction();
		ConnectionHolder holder = holder();
		Connection connection = holder.getConnection();
		SpringManagedTransaction transaction = new SpringManagedTransaction(dataSource);
		assertSame(connection, transaction.getConnection());
		assertSame(connection, transaction.getConnection());
		assertTrue(holder.isOpen());
		assertTrue(DataSourceUtils.isConnectionTransactional(connection, dataSource));
		assertFalse(DataSourceUtils.isConnectionTransactional(observer, dataSource));
		transaction.commit();
		transaction.rollback();
		transaction.close();
		assertManagedConnectionRetained(holder, connection);
		manager.rollback(status);
		assertReleased(status, 1);
	}

	@Test
	public void timeoutComesFromBoundHolderAndExpirationMarksOuterRollbackOnly() throws Exception {
		SpringManagedTransaction transaction = new SpringManagedTransaction(dataSource);
		assertNull(transaction.getTimeout());
		TransactionStatus status = manager.getTransaction();
		ConnectionHolder holder = holder();
		assertNull(transaction.getTimeout());
		holder.setTimeoutInSeconds(60);
		int remaining = transaction.getTimeout();
		assertTrue(remaining > 0 && remaining <= 60);
		holder.setTimeoutInMillis(-1);
		assertThrows(RuntimeException.class, transaction::getTimeout);
		assertTrue(status.isRollbackOnly());
		manager.rollback(status);
		assertNull(transaction.getTimeout());
		assertReleased(status, 1);
	}

	private ConnectionHolder holder() {
		return (ConnectionHolder) TransactionSynchronizationManager.getResource(dataSource);
	}

	private String committedName(long id) throws SQLException {
		try (var statement = observer.prepareStatement("SELECT name FROM users WHERE id = ?")) {
			statement.setLong(1, id);
			try (var result = statement.executeQuery()) {
				return result.next() ? result.getString(1) : null;
			}
		}
	}

	private void assertManagedConnectionRetained(ConnectionHolder expected, Connection connection) throws SQLException {
		assertSame(expected, holder());
		assertSame(connection, holder().getConnection());
		assertFalse(connection.isClosed());
		assertFalse(connection.getAutoCommit());
		if (TransactionSynchronizationManager.hasResource(factory)) {
			assertTrue("The shared SqlSession retains its connection until transaction completion", holder().isOpen());
		} else {
			assertFalse("A directly released transaction must balance its connection acquisition", holder().isOpen());
		}
		assertEquals(1, dataSource.connections.size());
		assertEquals(0, dataSource.commits);
		assertEquals(0, dataSource.rollbacks);
	}

	private void assertReleased(TransactionStatus status, int connectionCount) throws SQLException {
		assertTrue(status.isCompleted());
		assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
		assertConnectionsClosed(connectionCount);
	}

	private void assertConnectionsClosed(int count) throws SQLException {
		assertEquals(count, dataSource.connections.size());
		for (Connection connection : dataSource.connections) assertTrue(connection.isClosed());
	}

	private static class TrackingDataSource extends UnpooledDataSource {
		private final List<Connection> connections = new ArrayList<>();
		private boolean autoCommit = true;
		private int commits;
		private int rollbacks;

		TrackingDataSource(String url) {
			super("org.h2.Driver", url);
		}

		@Override
		public Connection getConnection() throws SQLException {
			Connection connection = super.getConnection();
			connection.setAutoCommit(autoCommit);
			connections.add(connection);
			return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
				new Class<?>[]{Connection.class}, (proxy, method, args) -> {
					if (method.getName().equals("commit")) commits++;
					if (method.getName().equals("rollback")) rollbacks++;
					try {
						return method.invoke(connection, args);
					} catch (InvocationTargetException error) {
						throw error.getTargetException();
					}
				});
		}
	}
}
