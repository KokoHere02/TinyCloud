package org.springframework.batis.spring;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.batis.session.Configuration;
import org.batis.session.ExecutorType;
import org.batis.session.SqlSession;
import org.batis.session.SqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.batis.mapper.MapperFactoryBean;
import org.springframework.batis.spring.SqlSessionTemplateTest.UserMapper;
import org.springframework.jdbc.datasource.ConnectionHolder;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.Assert.*;

public class SqlSessionReuseTest {
	private JdbcDataSource dataSource;
	private Connection observer;
	private DataSourceTransactionManager manager;
	private TrackingFactory factory;
	private UserMapper mapper;

	@Before
	public void setUp() throws Exception {
		dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:session_reuse_" + UUID.randomUUID());
		observer = dataSource.getConnection();
		try (var statement = observer.createStatement()) {
			statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50))");
			statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice')");
		}
		SqlSessionFactoryBean factoryBean = new SqlSessionFactoryBean();
		factoryBean.setDataSource(dataSource);
		factory = new TrackingFactory(factoryBean.getObject());
		MapperFactoryBean<UserMapper> mapperBean = new MapperFactoryBean<>(UserMapper.class);
		mapperBean.setSqlSessionFactory(factory);
		mapperBean.afterPropertiesSet();
		mapper = mapperBean.getObject();
		manager = new DataSourceTransactionManager(dataSource);
	}

	@After
	public void tearDown() throws Exception {
		// Safety cleanup on assertion failure; lifecycle assertions run before this method.
		try {
			if (factory != null) {
				TransactionSynchronizationManager.unbindResourceIfPossible(factory);
				for (SessionRecord record : factory.sessions) record.delegate.close();
			}
		} finally {
			try {
				ConnectionHolder holder = (ConnectionHolder)
					TransactionSynchronizationManager.unbindResourceIfPossible(dataSource);
				if (holder != null) holder.getConnection().close();
			} finally {
				if (TransactionSynchronizationManager.isSynchronizationActive()) {
					TransactionSynchronizationManager.clearSynchronization();
				}
				if (observer != null) observer.close();
			}
		}
	}

	@Test
	public void mapperCallsReuseOneSessionUntilCommitThenNextTransactionGetsNewSession() throws Exception {
		TransactionStatus status = manager.getTransaction();
		Connection connection = transactionConnection();
		assertTrue(TransactionSynchronizationManager.isSynchronizationActive());
		assertEquals(1, mapper.insert(2, "Bob"));
		SqlSessionHolder holder = sessionHolder();
		SqlSession first = holder.getSqlSession();
		assertEquals(1, mapper.rename(1, "Ann"));
		assertEquals("Bob", mapper.findName(2));
		assertSame(first, sessionHolder().getSqlSession());
		assertEquals(1, factory.sessions.size());
		assertEquals(1, TransactionSynchronizationManager.getSynchronizations().size());
		assertFalse(holder.isOpen());
		assertEquals(0, factory.sessions.get(0).closeCalls);
		assertFalse(connection.isClosed());
		assertEquals("Alice", committedName(1));
		assertNull(committedName(2));
		manager.commit(status);
		assertCompleted(status, holder, connection, 0);
		assertEquals("Ann", committedName(1));
		assertEquals("Bob", committedName(2));

		TransactionStatus next = manager.getTransaction();
		Connection nextConnection = transactionConnection();
		assertEquals("Bob", mapper.findName(2));
		SqlSessionHolder nextHolder = sessionHolder();
		assertNotSame(first, nextHolder.getSqlSession());
		assertEquals(2, factory.sessions.size());
		manager.commit(next);
		assertCompleted(next, nextHolder, nextConnection, 1);
	}

	@Test
	public void rollbackClosesSessionAndNextTransactionCannotReuseItsCache() throws Exception {
		TransactionStatus status = manager.getTransaction();
		Connection connection = transactionConnection();
		assertEquals(1, mapper.rename(1, "Uncommitted"));
		assertEquals("Uncommitted", mapper.findName(1));
		SqlSessionHolder holder = sessionHolder();
		manager.rollback(status);
		assertCompleted(status, holder, connection, 0);
		assertEquals("Alice", committedName(1));
		TransactionStatus next = manager.getTransaction();
		Connection nextConnection = transactionConnection();
		assertEquals("Alice", mapper.findName(1));
		SqlSessionHolder nextHolder = sessionHolder();
		assertNotSame(holder.getSqlSession(), nextHolder.getSqlSession());
		manager.rollback(next);
		assertCompleted(next, nextHolder, nextConnection, 1);
	}

	@Test
	public void requiresNewUsesIndependentSessionAndRestoresOuterSession() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection outerConnection = transactionConnection();
		assertEquals("Alice", mapper.findName(1));
		SqlSessionHolder outerHolder = sessionHolder();
		TransactionStatus inner = manager.getTransaction(new TransactionDefinition() {
			@Override
			public int getPropagationBehavior() { return PROPAGATION_REQUIRES_NEW; }
		});
		Connection innerConnection = transactionConnection();
		assertNotSame(outerConnection, innerConnection);
		assertFalse(TransactionSynchronizationManager.hasResource(factory));
		assertEquals(1, mapper.insert(2, "Inner"));
		SqlSessionHolder innerHolder = sessionHolder();
		assertNotSame(outerHolder, innerHolder);
		manager.commit(inner);
		assertTrue(innerConnection.isClosed());
		assertEquals(1, factory.sessions.get(1).closeCalls);
		assertSame(outerConnection, transactionConnection());
		assertSame(outerHolder, sessionHolder());
		assertEquals(0, factory.sessions.get(0).closeCalls);
		assertEquals(1, mapper.insert(3, "Outer"));
		manager.rollback(outer);
		assertEquals("Inner", committedName(2));
		assertNull(committedName(3));
		assertCompleted(outer, outerHolder, outerConnection, 0);
	}

	@Test
	public void nestedRollbackKeepsOuterSessionAndOuterWrites() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection connection = transactionConnection();
		mapper.insert(2, "Outer");
		SqlSessionHolder holder = sessionHolder();
		TransactionStatus inner = nested();
		mapper.insert(3, "Inner");
		manager.rollback(inner);
		assertSame(connection, transactionConnection());
		assertSame(holder, sessionHolder());
		assertEquals(0, factory.sessions.get(0).closeCalls);
		assertFalse(outer.isRollbackOnly());
		assertEquals("Outer", mapper.findName(2));
		assertNull(mapper.findName(3));
		manager.commit(outer);
		assertEquals("Outer", committedName(2));
		assertNull(committedName(3));
		assertCompleted(outer, holder, connection, 0);
	}

	@Test
	public void nestedCommitSharesSessionAndRemainsSubjectToOuterRollback() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection connection = transactionConnection();
		mapper.insert(2, "Outer");
		SqlSessionHolder holder = sessionHolder();
		TransactionStatus inner = nested();
		mapper.insert(3, "Inner");
		manager.commit(inner);
		assertSame(holder, sessionHolder());
		assertEquals(1, factory.sessions.size());
		assertEquals(0, factory.sessions.get(0).closeCalls);
		assertNull(committedName(2));
		assertNull(committedName(3));
		manager.rollback(outer);
		assertNull(committedName(2));
		assertNull(committedName(3));
		assertCompleted(outer, holder, connection, 0);
	}

	@Test
	public void nestedRollbackMustDiscardCachedValuesFromRolledBackWrites() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection connection = transactionConnection();
		mapper.rename(1, "Outer");
		SqlSessionHolder holder = sessionHolder();
		TransactionStatus inner = nested();
		mapper.rename(1, "Inner");
		assertEquals("Inner", mapper.findName(1)); // Populate the session cache before rollback.
		manager.rollback(inner);
		assertSame(holder, sessionHolder());
		assertEquals("Outer", mapper.findName(1));
		manager.commit(outer);
		assertEquals("Outer", committedName(1));
		assertCompleted(outer, holder, connection, 0);
	}

	private TransactionStatus nested() {
		return manager.getTransaction(new TransactionDefinition() {
			@Override
			public int getPropagationBehavior() { return PROPAGATION_NESTED; }
		});
	}

	private TransactionStatus propagation(int behavior) {
		return manager.getTransaction(new TransactionDefinition() {
			@Override
			public int getPropagationBehavior() { return behavior; }
		});
	}

	@Test
	public void supportsAndMandatoryReuseOuterSqlSessionUntilOuterRollback() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection connection = transactionConnection();
		mapper.insert(2, "Outer");
		SqlSessionHolder holder = sessionHolder();
		TransactionStatus mandatory = propagation(TransactionDefinition.PROPAGATION_MANDATORY);
		mapper.insert(3, "Mandatory");
		manager.commit(mandatory);
		TransactionStatus supports = propagation(TransactionDefinition.PROPAGATION_SUPPORTS);
		mapper.insert(4, "Supports");
		manager.commit(supports);
		assertSame(holder, sessionHolder());
		assertEquals(1, factory.sessions.size());
		assertEquals(0, factory.sessions.get(0).closeCalls);
		manager.rollback(outer);
		assertNull(committedName(2));
		assertNull(committedName(3));
		assertNull(committedName(4));
		assertCompleted(outer, holder, connection, 0);
	}

	@Test
	public void nonTransactionalPropagationUsesSeparateSessionsAndKeepsAutoCommittedWrites() throws Exception {
		int id = 2;
		for (int behavior : new int[]{TransactionDefinition.PROPAGATION_SUPPORTS,
			TransactionDefinition.PROPAGATION_NEVER, TransactionDefinition.PROPAGATION_NOT_SUPPORTED}) {
			TransactionStatus status = propagation(behavior);
			mapper.insert(id, "Committed");
			assertEquals("Committed", mapper.findName(id));
			manager.rollback(status); // Cannot undo already committed nontransactional writes.
			assertEquals("Committed", committedName(id++));
			assertFalse(TransactionSynchronizationManager.hasResource(factory));
			assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
			assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
		}
		assertEquals(6, factory.sessions.size());
		for (SessionRecord session : factory.sessions) assertEquals(1, session.closeCalls);
	}

	@Test
	public void notSupportedCommitRestoresSessionAndItsWritesSurviveOuterRollback() throws Exception {
		assertNotSupportedSessionRestoration(false);
	}

	@Test
	public void notSupportedRollbackRestoresSessionAndCannotUndoItsWrites() throws Exception {
		assertNotSupportedSessionRestoration(true);
	}

	private void assertNotSupportedSessionRestoration(boolean rollback) throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection connection = transactionConnection();
		mapper.insert(2, "Outer");
		SqlSessionHolder holder = sessionHolder();
		List<TransactionSynchronization> callbacks = TransactionSynchronizationManager.getSynchronizations();
		TransactionStatus inner = propagation(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
		assertFalse(TransactionSynchronizationManager.hasResource(factory));
		assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
		assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
		mapper.insert(3, "Independent");
		assertEquals("Independent", mapper.findName(3));
		assertEquals(3, factory.sessions.size());
		assertEquals(1, factory.sessions.get(1).closeCalls);
		assertEquals(1, factory.sessions.get(2).closeCalls);
		assertFalse(TransactionSynchronizationManager.hasResource(factory));
		if (rollback) manager.rollback(inner);
		else manager.commit(inner);
		assertSame(connection, transactionConnection());
		assertSame(holder, sessionHolder());
		assertEquals(callbacks, TransactionSynchronizationManager.getSynchronizations());
		assertEquals(0, factory.sessions.get(0).closeCalls);
		assertFalse(outer.isRollbackOnly());
		assertEquals("Outer", mapper.findName(2));
		manager.rollback(outer);
		assertNull(committedName(2));
		assertEquals("Independent", committedName(3));
		assertCompleted(outer, holder, connection, 0);
	}

	@Test
	public void participantCompletionKeepsOuterSessionBoundAndOpen() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection connection = transactionConnection();
		assertEquals("Alice", mapper.findName(1));
		SqlSessionHolder holder = sessionHolder();
		TransactionStatus inner = manager.getTransaction();
		assertEquals(1, mapper.rename(1, "Ann"));
		manager.commit(inner);
		assertSame(holder, sessionHolder());
		assertEquals(0, factory.sessions.get(0).closeCalls);
		assertTrue(TransactionSynchronizationManager.isSynchronizationActive());
		assertEquals("Alice", committedName(1));
		manager.commit(outer);
		assertCompleted(outer, holder, connection, 0);
	}

	@Test
	public void repeatedAcquisitionsBalanceReferencesWithoutClosingSession() throws Exception {
		TransactionStatus status = manager.getTransaction();
		Connection connection = transactionConnection();
		SqlSession first = SqlSessionUtils.getSqlSession(factory, ExecutorType.SIMPLE);
		SqlSession second = SqlSessionUtils.getSqlSession(factory, ExecutorType.SIMPLE);
		SqlSessionHolder holder = sessionHolder();
		assertSame(first, second);
		SqlSessionUtils.closeSqlSession(first, factory);
		assertTrue(holder.isOpen());
		SqlSessionUtils.closeSqlSession(second, factory);
		assertFalse(holder.isOpen());
		assertEquals(0, factory.sessions.get(0).closeCalls);
		manager.commit(status);
		assertCompleted(status, holder, connection, 0);
	}

	@Test
	public void afterCompletionClosesAndUnbindsSessionStillReferencedAtCommit() throws Exception {
		assertOutstandingSessionCleaned(true);
	}

	@Test
	public void afterCompletionClosesAndUnbindsSessionStillReferencedAtRollback() throws Exception {
		assertOutstandingSessionCleaned(false);
	}

	private void assertOutstandingSessionCleaned(boolean commit) throws Exception {
		TransactionStatus status = manager.getTransaction();
		Connection connection = transactionConnection();
		SqlSession session = SqlSessionUtils.getSqlSession(factory, ExecutorType.SIMPLE);
		SqlSessionHolder holder = sessionHolder();
		assertTrue(holder.isOpen());
		assertEquals(1, session.getMapper(UserMapper.class).insert(2, "Bob"));
		// Intentionally leave a reference outstanding to exercise afterCompletion's fallback.
		if (commit) manager.commit(status);
		else manager.rollback(status);
		assertCompleted(status, holder, connection, 0);
		assertEquals(commit ? "Bob" : null, committedName(2));
	}

	@Test
	public void beforeCommitFailureStillClosesAndUnbindsSession() throws Exception {
		TransactionStatus status = manager.getTransaction();
		Connection connection = transactionConnection();
		RuntimeException failure = new IllegalStateException("Injected beforeCommit failure");
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void beforeCommit(boolean readOnly) { throw failure; }
		});
		assertEquals(1, mapper.insert(2, "Bob"));
		SqlSessionHolder holder = sessionHolder();
		TransactionException error = assertThrows(TransactionException.class, () -> manager.commit(status));
		assertSame(failure, error.getCause());
		assertNull(committedName(2));
		assertCompleted(status, holder, connection, 0);
	}

	@Test
	public void nonTransactionalCallsUseSeparateSessionsAndCloseEachOne() throws Exception {
		assertEquals("Alice", mapper.findName(1));
		assertEquals(1, factory.sessions.size());
		assertEquals(1, factory.sessions.get(0).closeCalls);
		assertEquals(1, mapper.rename(1, "Ann"));
		assertEquals(2, factory.sessions.size());
		assertNotSame(factory.sessions.get(0).proxy, factory.sessions.get(1).proxy);
		assertEquals(1, factory.sessions.get(1).closeCalls);
		assertEquals("Ann", committedName(1));
		assertFalse(TransactionSynchronizationManager.hasResource(factory));
		assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
	}

	private Connection transactionConnection() {
		return ((ConnectionHolder) TransactionSynchronizationManager.getResource(dataSource)).getConnection();
	}

	private SqlSessionHolder sessionHolder() {
		SqlSessionHolder holder = (SqlSessionHolder) TransactionSynchronizationManager.getResource(factory);
		assertNotNull("The transaction must bind a SqlSessionHolder", holder);
		return holder;
	}

	private void assertCompleted(TransactionStatus status, SqlSessionHolder holder,
		Connection connection, int sessionIndex) throws Exception {
		assertTrue(status.isCompleted());
		assertFalse(TransactionSynchronizationManager.hasResource(factory));
		assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
		assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
		assertFalse(holder.isOpen());
		assertFalse(holder.isSynchronizedWithTransaction());
		assertEquals(1, factory.sessions.get(sessionIndex).closeCalls);
		assertTrue(connection.isClosed());
	}

	private String committedName(long id) throws Exception {
		try (var statement = observer.prepareStatement("SELECT name FROM users WHERE id = ?")) {
			statement.setLong(1, id);
			try (var result = statement.executeQuery()) {
				return result.next() ? result.getString(1) : null;
			}
		}
	}

	private static class TrackingFactory implements SqlSessionFactory {
		private final SqlSessionFactory delegate;
		private final List<SessionRecord> sessions = new ArrayList<>();

		TrackingFactory(SqlSessionFactory delegate) { this.delegate = delegate; }

		@Override
		public SqlSession openSession() { return track(delegate.openSession()); }
		@Override
		public SqlSession openSession(boolean autoCommit) { return track(delegate.openSession(autoCommit)); }
		@Override
		public Configuration getConfiguration() { return delegate.getConfiguration(); }

		private SqlSession track(SqlSession session) {
			SessionRecord record = new SessionRecord(session);
			sessions.add(record);
			return record.proxy;
		}
	}

	private static class SessionRecord {
		private final SqlSession delegate;
		private final SqlSession proxy;
		private int closeCalls;

		SessionRecord(SqlSession delegate) {
			this.delegate = delegate;
			this.proxy = (SqlSession) Proxy.newProxyInstance(SqlSession.class.getClassLoader(),
				new Class<?>[]{SqlSession.class}, (proxy, method, args) -> {
					if (method.getName().equals("close")) closeCalls++;
					try {
						return method.invoke(delegate, args);
					} catch (InvocationTargetException error) {
						throw error.getTargetException();
					}
				});
		}
	}
}
