package org.springframework.jdbc.datasource;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.Assert.*;

public class DataSourceTransactionManagerTest {
	private JdbcDataSource database;
	private DataSource dataSource;
	private DataSourceTransactionManager manager;
	private Connection observer;
	private final List<Connection> connections = new ArrayList<>();
	private SQLException beginFailure;
	private SQLException commitFailure;
	private SQLException rollbackFailure;
	private SQLException releaseSavepointFailure;
	private SQLException savepointFailure;
	private SQLException restoreFailure;
	private SQLException closeFailure;
	private SQLException isolationSetupFailure;
	private SQLException isolationRestoreFailure;
	private SQLException readOnlyRestoreFailure;
	private final List<String> connectionEvents = new ArrayList<>();
	private boolean initialAutoCommit = true;
	private int commits;
	private int rollbacks;
	private int restores;

	@Before
	public void setUp() throws Exception {
		database = new JdbcDataSource();
		database.setURL("jdbc:h2:mem:manager_" + UUID.randomUUID());
		observer = database.getConnection();
		try (var statement = observer.createStatement()) {
			statement.execute("CREATE TABLE entries (id INT PRIMARY KEY)");
		}
		dataSource = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
			new Class<?>[]{DataSource.class}, (proxy, method, args) -> {
				if (method.getName().equals("getConnection")) {
					return trackedConnection();
				}
				try {
					return method.invoke(database, args);
				} catch (InvocationTargetException error) {
					throw error.getTargetException();
				}
			});
		manager = new DataSourceTransactionManager(dataSource);
	}

	@After
	public void tearDown() throws Exception {
		TransactionSynchronizationManager.unbindResourceIfPossible(dataSource);
		try {
			for (Connection connection : connections) {
				connection.close();
			}
		} finally {
			observer.close();
		}
	}

	@Test
	public void beginAndCommitMakeWritesVisibleAndReleaseConnection() throws Exception {
		TransactionStatus status = manager.getTransaction();
		assertTrue(status.isNewTransaction());
		assertFalse(status.isCompleted());
		assertFalse(connection().getAutoCommit());
		insert(1);
		assertEquals(0, count());
		manager.commit(status);
		assertEquals(1, count());
		assertEquals(1, commits);
		assertEquals(1, restores);
		assertCleaned(status);
	}

	@Test
	public void rollbackDiscardsWritesAndAllowsNextTransaction() throws Exception {
		TransactionStatus first = manager.getTransaction();
		insert(1);
		manager.rollback(first);
		assertEquals(0, count());
		assertCleaned(first);
		TransactionStatus second = manager.getTransaction();
		assertTrue(second.isNewTransaction());
		insert(2);
		manager.commit(second);
		assertEquals(1, count());
		assertEquals(2, connections.size());
		assertCleaned(second);
	}

	@Test
	public void participatingCommitDoesNotCommitOrCloseOuterConnection() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection original = connection();
		insert(1);
		TransactionStatus inner = manager.getTransaction();
		assertFalse(inner.isNewTransaction());
		assertSame(original, connection());
		insert(2);
		manager.commit(inner);
		assertTrue(inner.isCompleted());
		assertFalse(outer.isCompleted());
		assertFalse(original.isClosed());
		assertEquals(0, commits);
		assertEquals(0, count());
		assertEquals(1, connections.size());
		manager.commit(outer);
		assertEquals(2, count());
		assertCleaned(outer);
	}

	@Test
	public void participatingRollbackMarksOuterTransactionAndCommitReportsRollback() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		insert(1);
		TransactionStatus inner = manager.getTransaction();
		insert(2);
		manager.rollback(inner);
		assertTrue(inner.isCompleted());
		assertTrue(outer.isRollbackOnly());
		assertEquals(0, rollbacks);
		assertFalse(connection().isClosed());
		assertThrows(UnexpectedRollbackException.class, () -> manager.commit(outer));
		assertEquals(0, count());
		assertEquals(1, rollbacks);
		assertCleaned(outer);
	}

	@Test
	public void localRollbackOnlyOnParticipantPropagatesAtCompletion() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		TransactionStatus inner = manager.getTransaction();
		insert(1);
		inner.setRollbackOnly();
		assertTrue(inner.isRollbackOnly());
		manager.commit(inner);
		assertTrue(outer.isRollbackOnly());
		assertThrows(UnexpectedRollbackException.class, () -> manager.commit(outer));
		assertEquals(0, count());
		assertCleaned(outer);
	}

	@Test
	public void localRollbackOnlyOnOwnerRollsBackWithoutUnexpectedRollback() throws Exception {
		TransactionStatus status = manager.getTransaction();
		insert(1);
		status.setRollbackOnly();
		manager.commit(status);
		assertEquals(0, count());
		assertEquals(0, commits);
		assertEquals(1, rollbacks);
		assertCleaned(status);
	}

	@Test
	public void completedForeignAndUnassociatedStatusesAreRejected() throws Exception {
		TransactionStatus status = manager.getTransaction();
		DataSourceTransactionManager other = new DataSourceTransactionManager(dataSource);
		assertThrows(IllegalArgumentException.class, () -> other.commit(status));
		assertThrows(IllegalArgumentException.class, () -> manager.commit(new SimpleTransactionStatus()));
		manager.commit(status);
		assertThrows(IllegalStateException.class, () -> manager.commit(status));
		assertThrows(IllegalStateException.class, () -> manager.rollback(status));
		assertThrows(IllegalStateException.class, status::setRollbackOnly);
		assertCleaned(status);
	}

	@Test
	public void beginFailureClosesConnectionAndLeavesNoBinding() throws Exception {
		beginFailure = new SQLException("begin failed");
		TransactionException error = assertThrows(TransactionException.class, manager::getTransaction);
		assertSame(beginFailure, error.getCause());
		assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
		assertTrue(connections.get(0).isClosed());
	}

	@Test
	public void commitFailureRollsBackAndPreservesCause() throws Exception {
		TransactionStatus status = manager.getTransaction();
		insert(1);
		commitFailure = new SQLException("commit failed");
		TransactionException error = assertThrows(TransactionException.class, () -> manager.commit(status));
		assertSame(commitFailure, error.getCause());
		assertEquals(1, rollbacks);
		assertEquals(0, count());
		assertCleaned(status);
	}

	@Test
	public void rollbackFailureStillClosesWithoutRestoringAutoCommit() throws Exception {
		TransactionStatus status = manager.getTransaction();
		insert(1);
		rollbackFailure = new SQLException("rollback failed");
		TransactionException error = assertThrows(TransactionException.class, () -> manager.rollback(status));
		assertSame(rollbackFailure, error.getCause());
		assertEquals(0, restores);
		assertEquals(0, count());
		assertCleaned(status);
	}

	@Test
	public void cleanupFailuresDoNotHideCommitFailure() throws Exception {
		TransactionStatus status = manager.getTransaction();
		insert(1);
		commitFailure = new SQLException("commit failed");
		restoreFailure = new SQLException("restore failed");
		closeFailure = new SQLException("close failed");
		TransactionException error = assertThrows(TransactionException.class, () -> manager.commit(status));
		assertSame(commitFailure, error.getCause());
		assertArrayEquals(new Throwable[]{restoreFailure, closeFailure}, error.getSuppressed());
		assertEquals(0, count());
		assertCleaned(status);
	}

	@Test
	public void initiallyManualCommitConnectionIsNotSwitchedToAutoCommit() throws Exception {
		initialAutoCommit = false;
		TransactionStatus status = manager.getTransaction();
		insert(1);
		manager.commit(status);
		assertEquals(1, count());
		assertEquals(0, restores);
		assertCleaned(status);
	}

	@Test
	public void transactionsAreThreadBoundAndWorkerThreadCanBeReused() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection outerConnection = connection();
		ExecutorService executor = Executors.newSingleThreadExecutor();
		try {
			executor.submit(() -> {
				assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
				assertThrows(IllegalStateException.class, () -> manager.commit(outer));
				TransactionStatus worker = manager.getTransaction();
				assertTrue(worker.isNewTransaction());
				assertNotSame(outerConnection, connection());
				manager.rollback(worker);
				return null;
			}).get(5, TimeUnit.SECONDS);
			executor.submit(() -> assertFalse(TransactionSynchronizationManager.hasResource(dataSource)))
				.get(5, TimeUnit.SECONDS);
			assertSame(outerConnection, connection());
			manager.rollback(outer);
			assertCleaned(outer);
		} finally {
			executor.shutdownNow();
		}
	}

	@Test
	public void simpleStatusMaintainsItsFlags() {
		SimpleTransactionStatus status = new SimpleTransactionStatus(false);
		assertFalse(status.isNewTransaction());
		assertFalse(status.isRollbackOnly());
		assertFalse(status.isCompleted());
		status.setRollbackOnly();
		assertTrue(status.isRollbackOnly());
		status.setCompleted();
		assertTrue(status.isCompleted());
		assertTrue(new SimpleTransactionStatus().isNewTransaction());
	}

	@Test
	public void afterCommitFailurePreservesCommittedDataAndStillCompletes() throws Exception {
		TransactionStatus status = manager.getTransaction();
		insert(1);
		RuntimeException failure = new RuntimeException("afterCommit failed");
		List<Integer> outcomes = new ArrayList<>();
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() { throw failure; }
			@Override
			public void afterCompletion(int outcome) { outcomes.add(outcome); }
		});
		TransactionException error = assertThrows(TransactionException.class, () -> manager.commit(status));
		assertSame(failure, error.getCause());
		assertEquals(1, count());
		assertEquals(1, commits);
		assertEquals(0, rollbacks);
		assertEquals(List.of(TransactionSynchronization.STATUS_COMMITTED), outcomes);
		assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
		assertCleaned(status);
	}

	@Test
	public void completionCallbackFailuresDoNotSkipOtherCallbacksOrRollbackCommit() throws Exception {
		TransactionStatus status = manager.getTransaction();
		insert(1);
		List<String> events = new ArrayList<>();
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void beforeCompletion() {
				events.add("first before");
				throw new AssertionError("beforeCompletion failed");
			}
			@Override
			public void afterCompletion(int outcome) {
				events.add("first after " + outcome);
				throw new IllegalStateException("afterCompletion failed");
			}
		});
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void beforeCompletion() { events.add("second before"); }
			@Override
			public void afterCompletion(int outcome) { events.add("second after " + outcome); }
		});
		manager.commit(status);
		assertEquals(List.of("first before", "second before", "first after 0", "second after 0"), events);
		assertEquals(1, count());
		assertEquals(0, rollbacks);
		assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
		assertCleaned(status);
	}

	@Test
	public void beforeCommitFailureRollsBackAndRunsCompletionExactlyOnce() throws Exception {
		TransactionStatus status = manager.getTransaction();
		insert(1);
		RuntimeException failure = new RuntimeException("beforeCommit failed");
		List<String> events = new ArrayList<>();
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void beforeCommit(boolean readOnly) { throw failure; }
		});
		registerCompletionRecorder(events);
		TransactionException error = assertThrows(TransactionException.class, () -> manager.commit(status));
		assertSame(failure, error.getCause());
		assertEquals(List.of("before", "after 1"), events);
		assertEquals(0, commits);
		assertEquals(1, rollbacks);
		assertEquals(0, count());
		assertCleaned(status);
	}

	@Test
	public void jdbcCommitFailureDoesNotRepeatBeforeCompletion() throws Exception {
		TransactionStatus status = manager.getTransaction();
		insert(1);
		List<String> events = new ArrayList<>();
		registerCompletionRecorder(events);
		commitFailure = new SQLException("commit failed");
		TransactionException error = assertThrows(TransactionException.class, () -> manager.commit(status));
		assertSame(commitFailure, error.getCause());
		assertEquals(List.of("before", "after 1"), events);
		assertEquals(0, count());
		assertCleaned(status);
	}

	@Test
	public void failedCompensatingRollbackReportsUnknownOutcome() throws Exception {
		TransactionStatus status = manager.getTransaction();
		List<String> events = new ArrayList<>();
		registerCompletionRecorder(events);
		commitFailure = new SQLException("commit failed");
		rollbackFailure = new SQLException("rollback failed");
		TransactionException error = assertThrows(TransactionException.class, () -> manager.commit(status));
		assertSame(commitFailure, error.getCause());
		assertSame(rollbackFailure, error.getSuppressed()[0]);
		assertEquals(List.of("before", "after 2"), events);
		assertEquals(0, restores);
		assertCleaned(status);
	}

	@Test
	public void explicitRollbackRunsOnlyCompletionCallbacks() throws Exception {
		TransactionStatus status = manager.getTransaction();
		insert(1);
		List<String> events = new ArrayList<>();
		registerCompletionRecorder(events);
		manager.rollback(status);
		assertEquals(List.of("before", "after 1"), events);
		assertEquals(0, count());
		assertCleaned(status);
	}

	private void registerCompletionRecorder(List<String> events) {
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void beforeCompletion() { events.add("before"); }
			@Override
			public void afterCommit() { events.add("committed"); }
			@Override
			public void afterCompletion(int outcome) { events.add("after " + outcome); }
		});
	}

	private Connection connection() {
		return ((ConnectionHolder) TransactionSynchronizationManager.getResource(dataSource)).getConnection();
	}

	private TransactionStatus requiresNew() {
		return manager.getTransaction(new TransactionDefinition() {
			@Override
			public int getPropagationBehavior() {
				return PROPAGATION_REQUIRES_NEW;
			}
		});
	}

	@Test
	public void requiresNewWithoutOuterTransactionCommitsAndCleansUp() throws Exception {
		TransactionStatus status = requiresNew();
		assertTrue(status.isNewTransaction());
		insert(1);
		manager.commit(status);
		assertEquals(1, count());
		assertCleaned(status);
		assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
	}

	@Test
	public void requiresNewCommitSurvivesOuterRollbackAndRestoresResources() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection original = connection();
		Object sessionKey = new Object();
		Object outerSession = new Object();
		TransactionSynchronizationManager.bindSynchronizedResource(sessionKey, outerSession);
		List<TransactionSynchronization> callbacks = TransactionSynchronizationManager.getSynchronizations();
		TransactionStatus inner = requiresNew();
		Connection innerConnection = connection();
		assertTrue(inner.isNewTransaction());
		assertNotSame(original, innerConnection);
		assertFalse(TransactionSynchronizationManager.hasResource(sessionKey));
		assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
		assertThrows(IllegalStateException.class, () -> manager.commit(outer));
		insert(2);
		manager.commit(inner);
		assertTrue(innerConnection.isClosed());
		assertSame(original, connection());
		assertSame(outerSession, TransactionSynchronizationManager.getResource(sessionKey));
		assertEquals(callbacks, TransactionSynchronizationManager.getSynchronizations());
		insert(1);
		manager.rollback(outer);
		assertEquals(1, count());
		assertFalse(TransactionSynchronizationManager.hasResource(sessionKey));
		assertCleaned(outer);
	}

	@Test
	public void requiresNewRollbackDoesNotMarkOuterRollbackOnly() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection original = connection();
		TransactionStatus inner = requiresNew();
		insert(2);
		manager.rollback(inner);
		assertSame(original, connection());
		assertFalse(outer.isRollbackOnly());
		insert(1);
		manager.commit(outer);
		assertEquals(1, count());
		assertCleaned(outer);
	}

	@Test
	public void requiresNewBeginFailureRestoresOuterConnectionAndCallbacks() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection original = connection();
		Object key = new Object();
		Object value = new Object();
		TransactionSynchronizationManager.bindSynchronizedResource(key, value);
		List<TransactionSynchronization> callbacks = TransactionSynchronizationManager.getSynchronizations();
		beginFailure = new SQLException("inner begin failed");
		assertThrows(TransactionException.class, this::requiresNew);
		assertSame(original, connection());
		assertSame(value, TransactionSynchronizationManager.getResource(key));
		assertEquals(callbacks, TransactionSynchronizationManager.getSynchronizations());
		assertTrue(connections.get(1).isClosed());
		beginFailure = null;
		insert(1);
		manager.commit(outer);
		assertEquals(1, count());
		assertCleaned(outer);
	}

	@Test
	public void nestedRequiresNewRestoresEachPreviousConnection() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection first = connection();
		TransactionStatus middle = requiresNew();
		Connection second = connection();
		TransactionStatus inner = requiresNew();
		assertNotSame(second, connection());
		manager.commit(inner);
		assertSame(second, connection());
		manager.rollback(middle);
		assertSame(first, connection());
		manager.commit(outer);
		assertCleaned(outer);
	}

	@Test
	public void requiresNewCompletionFailureStillRestoresOuter() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection original = connection();
		TransactionStatus inner = requiresNew();
		commitFailure = new SQLException("inner commit failed");
		assertThrows(TransactionException.class, () -> manager.commit(inner));
		assertSame(original, connection());
		assertTrue(TransactionSynchronizationManager.isSynchronizationActive());
		commitFailure = null;
		manager.commit(outer);
		assertCleaned(outer);
	}

	private TransactionStatus nested() {
		return manager.getTransaction(new TransactionDefinition() {
			@Override
			public int getPropagationBehavior() { return PROPAGATION_NESTED; }
		});
	}

	private TransactionDefinition readOnlySerializable(int propagation) {
		return new TransactionDefinition() {
			@Override
			public int getPropagationBehavior() { return propagation; }
			@Override
			public int getIsolationLevel() { return ISOLATION_SERIALIZABLE; }
			@Override
			public boolean isReadOnly() { return true; }
		};
	}

	private TransactionDefinition timed(int propagation, int seconds) {
		return new TransactionDefinition() {
			@Override
			public int getPropagationBehavior() { return propagation; }
			@Override
			public int getTimeout() { return seconds; }
		};
	}

	private TransactionStatus propagation(int behavior) {
		return manager.getTransaction(timed(behavior, TransactionDefinition.TIMEOUT_DEFAULT));
	}

	@Test
	public void mandatoryWithoutTransactionRejectsBeforeAcquiringConnection() {
		assertThrows(TransactionException.class, () -> propagation(TransactionDefinition.PROPAGATION_MANDATORY));
		assertTrue(connections.isEmpty());
		assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
		assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
	}

	@Test
	public void mandatoryCommitParticipatesWithoutCompletingOuterTransaction() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection original = connection();
		TransactionStatus inner = propagation(TransactionDefinition.PROPAGATION_MANDATORY);
		assertFalse(inner.isNewTransaction());
		assertSame(original, connection());
		insert(1);
		manager.commit(inner);
		assertTrue(inner.isCompleted());
		assertFalse(outer.isCompleted());
		assertEquals(0, commits);
		assertEquals(0, count());
		manager.commit(outer);
		assertEquals(1, count());
		assertCleaned(outer);
	}

	@Test
	public void mandatoryAndSupportsRollbackMarkSharedTransactionRollbackOnly() throws Exception {
		for (int behavior : new int[]{TransactionDefinition.PROPAGATION_MANDATORY, TransactionDefinition.PROPAGATION_SUPPORTS}) {
			TransactionStatus outer = manager.getTransaction();
			TransactionStatus inner = propagation(behavior);
			assertFalse(inner.isNewTransaction());
			insert(1);
			manager.rollback(inner);
			assertTrue(outer.isRollbackOnly());
			assertTrue(inner.isCompleted());
			assertThrows(UnexpectedRollbackException.class, () -> manager.commit(outer));
			assertEquals(0, count());
			assertCleaned(outer);
		}
	}

	@Test
	public void neverRejectsExistingTransactionWithoutChangingItsResources() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Object holder = TransactionSynchronizationManager.getResource(dataSource);
		List<TransactionSynchronization> callbacks = TransactionSynchronizationManager.getSynchronizations();
		assertThrows(TransactionException.class, () -> propagation(TransactionDefinition.PROPAGATION_NEVER));
		assertSame(holder, TransactionSynchronizationManager.getResource(dataSource));
		assertEquals(callbacks, TransactionSynchronizationManager.getSynchronizations());
		assertFalse(outer.isRollbackOnly());
		insert(1);
		manager.commit(outer);
		assertEquals(1, count());
		assertCleaned(outer);
	}

	@Test
	public void nonTransactionalStatusesCompleteWithoutConnectionsOrSynchronization() {
		for (int behavior : new int[]{TransactionDefinition.PROPAGATION_NEVER,
			TransactionDefinition.PROPAGATION_SUPPORTS, TransactionDefinition.PROPAGATION_NOT_SUPPORTED}) {
			for (boolean rollback : new boolean[]{false, true}) {
				TransactionStatus status = propagation(behavior);
				assertFalse(status.isNewTransaction());
				assertFalse(status.isRollbackOnly());
				assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
				assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
				if (rollback) { status.setRollbackOnly(); manager.rollback(status); }
				else manager.commit(status);
				assertTrue(status.isCompleted());
				assertThrows(IllegalStateException.class, () -> manager.commit(status));
				assertThrows(IllegalStateException.class, () -> manager.rollback(status));
			}
		}
		assertTrue(connections.isEmpty());
		assertEquals(0, commits);
		assertEquals(0, rollbacks);
	}

	@Test
	public void nonTransactionalStatusRejectsForeignManagerAndOtherThread() throws Exception {
		TransactionStatus status = propagation(TransactionDefinition.PROPAGATION_NEVER);
		DataSourceTransactionManager other = new DataSourceTransactionManager(dataSource);
		assertThrows(IllegalArgumentException.class, () -> other.commit(status));
		ExecutorService executor = Executors.newSingleThreadExecutor();
		try {
			executor.submit(() -> assertThrows(IllegalStateException.class, () -> manager.rollback(status))).get();
		} finally {
			executor.shutdownNow();
		}
		assertFalse(status.isCompleted());
		manager.commit(status);
	}

	@Test
	public void supportsCommitUsesOuterConnectionAndDeadline() throws Exception {
		TransactionStatus outer = manager.getTransaction(timed(TransactionDefinition.PROPAGATION_REQUIRED, 60));
		ConnectionHolder holder = (ConnectionHolder) TransactionSynchronizationManager.getResource(dataSource);
		Object deadline = holder.getDeadline();
		TransactionStatus inner = manager.getTransaction(timed(TransactionDefinition.PROPAGATION_SUPPORTS, 120));
		assertSame(holder, TransactionSynchronizationManager.getResource(dataSource));
		assertSame(deadline, holder.getDeadline());
		insert(1);
		manager.commit(inner);
		assertEquals(0, commits);
		manager.commit(outer);
		assertEquals(1, count());
		assertCleaned(outer);
	}

	@Test
	public void notSupportedCommitRestoresOuterResources() throws Exception {
		assertNotSupportedRestoration(false);
	}

	@Test
	public void notSupportedRollbackRestoresOuterResourcesWithoutMarkingOuter() throws Exception {
		assertNotSupportedRestoration(true);
	}

	private void assertNotSupportedRestoration(boolean rollback) throws Exception {
		TransactionStatus outer = manager.getTransaction(timed(TransactionDefinition.PROPAGATION_REQUIRED, 60));
		ConnectionHolder holder = (ConnectionHolder) TransactionSynchronizationManager.getResource(dataSource);
		Object deadline = holder.getDeadline();
		Object key = new Object();
		Object value = new Object();
		TransactionSynchronizationManager.bindSynchronizedResource(key, value);
		List<TransactionSynchronization> callbacks = TransactionSynchronizationManager.getSynchronizations();
		TransactionStatus inner = propagation(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
		assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
		assertFalse(TransactionSynchronizationManager.hasResource(key));
		assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
		assertFalse(holder.getConnection().isClosed());
		assertEquals(1, connections.size());
		if (rollback) manager.rollback(inner);
		else manager.commit(inner);
		assertTrue(inner.isCompleted());
		assertSame(holder, TransactionSynchronizationManager.getResource(dataSource));
		assertSame(deadline, holder.getDeadline());
		assertSame(value, TransactionSynchronizationManager.getResource(key));
		assertEquals(callbacks, TransactionSynchronizationManager.getSynchronizations());
		assertFalse(outer.isRollbackOnly());
		assertEquals(0, commits);
		assertEquals(0, rollbacks);
		insert(1);
		manager.commit(outer);
		assertEquals(1, count());
		assertCleaned(outer);
	}

	@Test
	public void commitRestoresConnectionAttributesAndReportsReadOnlyToCallbacks() throws Exception {
		TransactionStatus status = manager.getTransaction(readOnlySerializable(TransactionDefinition.PROPAGATION_REQUIRED));
		assertTrue(connection().isReadOnly());
		assertEquals(Connection.TRANSACTION_SERIALIZABLE, connection().getTransactionIsolation());
		List<Boolean> flags = new ArrayList<>();
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void beforeCommit(boolean readOnly) { flags.add(readOnly); }
		});
		manager.commit(status);
		assertEquals(List.of(true), flags);
		assertEquals(List.of("readOnly=true", "isolation=8", "isolation=2", "readOnly=false", "close"), connectionEvents);
		assertCleaned(status);
	}

	@Test
	public void rollbackRestoresConnectionAttributes() throws Exception {
		TransactionStatus status = manager.getTransaction(readOnlySerializable(TransactionDefinition.PROPAGATION_REQUIRED));
		manager.rollback(status);
		assertEquals(List.of("readOnly=true", "isolation=8", "isolation=2", "readOnly=false", "close"), connectionEvents);
		assertCleaned(status);
	}

	@Test
	public void expiredCommitRollsBackWritesAndCleansResources() throws Exception {
		TransactionStatus status = manager.getTransaction(timed(TransactionDefinition.PROPAGATION_REQUIRED, 60));
		insert(1);
		ConnectionHolder holder = (ConnectionHolder) TransactionSynchronizationManager.getResource(dataSource);
		holder.setTimeoutInMillis(-1); // Deterministic expiry without sleeping.
		TransactionException error = assertThrows(TransactionException.class, () -> manager.commit(status));
		assertEquals("Transaction timed out before commit", error.getMessage());
		assertEquals(0, count());
		assertEquals(0, commits);
		assertEquals(1, rollbacks);
		assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
		assertCleaned(status);
	}

	@Test
	public void timeoutRollbackFailureIsSuppressedAndStillCleansResources() throws Exception {
		TransactionStatus status = manager.getTransaction(timed(TransactionDefinition.PROPAGATION_REQUIRED, 60));
		((ConnectionHolder) TransactionSynchronizationManager.getResource(dataSource)).setTimeoutInMillis(-1);
		rollbackFailure = new SQLException("timeout rollback failed");
		TransactionException error = assertThrows(TransactionException.class, () -> manager.commit(status));
		assertEquals(1, error.getCause().getSuppressed().length);
		assertSame(rollbackFailure, error.getCause().getSuppressed()[0].getCause());
		assertEquals(0, restores);
		assertCleaned(status);
	}

	@Test
	public void participantsKeepOuterDeadlineAndConnectionAttributes() throws Exception {
		TransactionStatus outer = manager.getTransaction(timed(TransactionDefinition.PROPAGATION_REQUIRED, 60));
		ConnectionHolder holder = (ConnectionHolder) TransactionSynchronizationManager.getResource(dataSource);
		Object deadline = holder.getDeadline();
		TransactionStatus required = manager.getTransaction(readOnlySerializable(TransactionDefinition.PROPAGATION_REQUIRED));
		assertSame(deadline, holder.getDeadline());
		assertFalse(connection().isReadOnly());
		assertEquals(Connection.TRANSACTION_READ_COMMITTED, connection().getTransactionIsolation());
		manager.commit(required);
		TransactionStatus nested = manager.getTransaction(timed(TransactionDefinition.PROPAGATION_NESTED, 120));
		assertSame(deadline, holder.getDeadline());
		manager.commit(nested);
		manager.commit(outer);
		assertCleaned(outer);
	}

	@Test
	public void expiredParticipatingCommitLeavesCleanupToOuterTransaction() throws Exception {
		TransactionStatus outer = manager.getTransaction(timed(TransactionDefinition.PROPAGATION_REQUIRED, 60));
		TransactionStatus inner = manager.getTransaction();
		ConnectionHolder holder = (ConnectionHolder) TransactionSynchronizationManager.getResource(dataSource);
		holder.setTimeoutInMillis(-1);
		assertThrows(TransactionException.class, () -> manager.commit(inner));
		assertTrue(inner.isCompleted());
		assertFalse(outer.isCompleted());
		assertTrue(outer.isRollbackOnly());
		assertFalse(connection().isClosed());
		manager.rollback(outer);
		assertCleaned(outer);
	}

	@Test
	public void expiredRequiresNewCommitRestoresUnexpiredOuterDeadline() throws Exception {
		TransactionStatus outer = manager.getTransaction(timed(TransactionDefinition.PROPAGATION_REQUIRED, 60));
		ConnectionHolder outerHolder = (ConnectionHolder) TransactionSynchronizationManager.getResource(dataSource);
		Object deadline = outerHolder.getDeadline();
		TransactionStatus inner = manager.getTransaction(timed(TransactionDefinition.PROPAGATION_REQUIRES_NEW, 120));
		ConnectionHolder innerHolder = (ConnectionHolder) TransactionSynchronizationManager.getResource(dataSource);
		assertNotSame(outerHolder, innerHolder);
		assertNotSame(deadline, innerHolder.getDeadline());
		innerHolder.setTimeoutInMillis(-1);
		assertThrows(TransactionException.class, () -> manager.commit(inner));
		assertSame(outerHolder, TransactionSynchronizationManager.getResource(dataSource));
		assertSame(deadline, outerHolder.getDeadline());
		assertFalse(outer.isRollbackOnly());
		insert(1);
		manager.commit(outer);
		assertEquals(1, count());
		assertCleaned(outer);
	}

	@Test
	public void invalidTimeoutIsRejectedBeforeAcquiringConnection() {
		assertThrows(TransactionException.class,
			() -> manager.getTransaction(timed(TransactionDefinition.PROPAGATION_REQUIRED, -2)));
		assertTrue(connections.isEmpty());
		assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
	}

	@Test
	public void beginFailureRestoresChangedConnectionAttributesBeforeClose() {
		beginFailure = new SQLException("begin failed");
		TransactionException error = assertThrows(TransactionException.class,
			() -> manager.getTransaction(readOnlySerializable(TransactionDefinition.PROPAGATION_REQUIRED)));
		assertSame(beginFailure, error.getCause());
		assertEquals(List.of("readOnly=true", "isolation=8", "isolation=2", "readOnly=false", "close"),
			connectionEvents);
		assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
		assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
	}

	@Test
	public void partialIsolationSetupFailureRestoresBothAttributes() {
		isolationSetupFailure = new SQLException("isolation setup failed");
		TransactionException error = assertThrows(TransactionException.class,
			() -> manager.getTransaction(readOnlySerializable(TransactionDefinition.PROPAGATION_REQUIRED)));
		assertSame(isolationSetupFailure, error.getCause());
		assertEquals(List.of("readOnly=true", "isolation=8", "isolation=2", "readOnly=false", "close"),
			connectionEvents);
		assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
	}

	@Test
	public void failedAttributeRestorationStillClosesAndPreservesOriginalFailure() {
		beginFailure = new SQLException("begin failed");
		isolationRestoreFailure = new SQLException("isolation restore failed");
		readOnlyRestoreFailure = new SQLException("read-only restore failed");
		closeFailure = new SQLException("close failed");
		TransactionException error = assertThrows(TransactionException.class,
			() -> manager.getTransaction(readOnlySerializable(TransactionDefinition.PROPAGATION_REQUIRED)));
		assertSame(beginFailure, error.getCause());
		assertArrayEquals(new Throwable[]{isolationRestoreFailure, readOnlyRestoreFailure, closeFailure},
			beginFailure.getSuppressed());
		assertEquals("close", connectionEvents.getLast());
		assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
		assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
	}

	@Test
	public void requiresNewBeginFailureRestoresAttributesAndOuterContext() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection original = connection();
		Object key = new Object();
		Object value = new Object();
		TransactionSynchronizationManager.bindSynchronizedResource(key, value);
		List<TransactionSynchronization> callbacks = TransactionSynchronizationManager.getSynchronizations();
		connectionEvents.clear();
		beginFailure = new SQLException("inner begin failed");
		assertThrows(TransactionException.class,
			() -> manager.getTransaction(readOnlySerializable(TransactionDefinition.PROPAGATION_REQUIRES_NEW)));
		assertEquals(List.of("readOnly=true", "isolation=8", "isolation=2", "readOnly=false", "close"),
			connectionEvents);
		assertSame(original, connection());
		assertSame(value, TransactionSynchronizationManager.getResource(key));
		assertEquals(callbacks, TransactionSynchronizationManager.getSynchronizations());
		beginFailure = null;
		insert(1);
		manager.commit(outer);
		assertEquals(1, count());
		assertCleaned(outer);
	}

	@Test
	public void nestedWithoutOuterTransactionStartsAndCompletesPhysicalTransaction() throws Exception {
		TransactionStatus committed = nested();
		assertTrue(committed.isNewTransaction());
		insert(1);
		manager.commit(committed);
		assertEquals(1, count());
		assertCleaned(committed);
		TransactionStatus rolledBack = nested();
		assertTrue(rolledBack.isNewTransaction());
		insert(2);
		manager.rollback(rolledBack);
		assertEquals(1, count());
		assertCleaned(rolledBack);
	}

	@Test
	public void nestedCommitIsStillUndoneByOuterRollback() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		insert(1);
		TransactionStatus inner = nested();
		insert(2);
		manager.commit(inner);
		manager.rollback(outer);
		assertEquals(0, count());
		assertCleaned(outer);
	}

	@Test
	public void multipleNestedSavepointsRollBackOnlyTheirOwnScopes() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		insert(1);
		TransactionStatus middle = nested();
		insert(2);
		TransactionStatus inner = nested();
		insert(3);
		manager.rollback(inner);
		try (var statement = connection().createStatement();
			 var result = statement.executeQuery("SELECT COUNT(*) FROM entries")) {
			result.next();
			assertEquals(2, result.getInt(1));
		}
		manager.rollback(middle);
		insert(4);
		manager.commit(outer);
		assertEquals(2, count());
		assertCleaned(outer);
	}

	@Test
	public void nestedCompletionDefersTransactionCallbacksUntilOuterCompletion() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		List<String> events = new ArrayList<>();
		registerCompletionRecorder(events);
		List<TransactionSynchronization> callbacks = TransactionSynchronizationManager.getSynchronizations();
		TransactionStatus inner = nested();
		manager.rollback(inner);
		assertTrue(events.isEmpty());
		assertEquals(callbacks, TransactionSynchronizationManager.getSynchronizations());
		assertFalse(outer.isCompleted());
		manager.commit(outer);
		assertEquals(List.of("before", "committed", "after 0"), events);
		assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
		assertCleaned(outer);
	}

	@Test
	public void nestedSavepointCreationFailurePreservesCauseAndOuterTransaction() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection original = connection();
		insert(1);
		savepointFailure = new SQLException("savepoint creation failed");
		TransactionException error = assertThrows(TransactionException.class, this::nested);
		assertEquals("Could not create JDBC savepoint for nested transaction", error.getMessage());
		assertSame(savepointFailure, error.getCause());
		assertSame(original, connection());
		assertFalse(outer.isRollbackOnly());
		assertTrue(TransactionSynchronizationManager.isSynchronizationActive());
		savepointFailure = null;
		manager.commit(outer);
		assertEquals(1, count());
		assertCleaned(outer);
	}

	@Test
	public void nestedCommitWaitsForOuterCommit() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection original = connection();
		insert(1);
		TransactionStatus inner = nested();
		insert(2);
		manager.commit(inner);
		assertTrue(inner.isCompleted());
		assertFalse(inner.isNewTransaction());
		assertSame(original, connection());
		assertFalse(original.isClosed());
		assertEquals(0, commits);
		assertEquals(0, count());
		assertTrue(TransactionSynchronizationManager.isSynchronizationActive());
		manager.commit(outer);
		assertEquals(2, count());
		assertCleaned(outer);
	}

	@Test
	public void nestedRollbackAndLocalRollbackOnlyKeepOuterCommittable() throws Exception {
		TransactionStatus outer = manager.getTransaction();
		insert(1);
		TransactionStatus first = nested();
		insert(2);
		manager.rollback(first);
		assertTrue(first.isCompleted());
		assertFalse(outer.isRollbackOnly());
		TransactionStatus second = nested();
		insert(3);
		second.setRollbackOnly();
		manager.commit(second);
		assertTrue(second.isCompleted());
		assertFalse(outer.isRollbackOnly());
		manager.commit(outer);
		assertEquals(1, count());
		assertCleaned(outer);
	}

	@Test
	public void nestedRollbackFailureCompletesStatusAndPreventsOuterCommit() throws Exception {
		assertNestedCompletionFailure(false, false);
	}

	@Test
	public void nestedLocalRollbackOnlyFailureCompletesStatusAndPreventsOuterCommit() throws Exception {
		assertNestedCompletionFailure(true, false);
	}

	@Test
	public void nestedCommitReleaseFailureCompletesStatusAndPreventsOuterCommit() throws Exception {
		assertNestedCompletionFailure(true, true);
	}

	@Test
	public void nestedRollbackReleaseFailureCompletesStatusAndPreventsOuterCommit() throws Exception {
		assertNestedCompletionFailure(false, true);
	}

	private void assertNestedCompletionFailure(boolean commit, boolean release) throws Exception {
		TransactionStatus outer = manager.getTransaction();
		Connection original = connection();
		insert(1);
		TransactionStatus inner = nested();
		insert(2);
		SQLException failure = new SQLException("savepoint operation failed");
		if (release) {
			releaseSavepointFailure = failure;
		} else {
			rollbackFailure = failure;
			if (commit) inner.setRollbackOnly();
		}
		TransactionException error = assertThrows(TransactionException.class, () -> {
			if (commit) manager.commit(inner);
			else manager.rollback(inner);
		});
		assertSame(failure, error.getCause());
		assertEquals("Could not " + (release ? "release" : "roll back to")
			+ " JDBC savepoint for nested transaction; outer transaction marked rollback-only",
			error.getMessage());
		assertTrue(inner.isCompleted());
		assertTrue(outer.isRollbackOnly());
		assertSame(original, connection());
		assertFalse(original.isClosed());
		assertThrows(IllegalStateException.class, () -> manager.commit(inner));
		rollbackFailure = null;
		releaseSavepointFailure = null;
		assertThrows(UnexpectedRollbackException.class, () -> manager.commit(outer));
		assertEquals(0, count());
		assertCleaned(outer);
	}

	private void insert(int id) throws SQLException {
		try (var statement = connection().prepareStatement("INSERT INTO entries VALUES (?)")) {
			statement.setInt(1, id);
			statement.executeUpdate();
		}
	}

	private int count() throws SQLException {
		try (var statement = observer.createStatement(); var result = statement.executeQuery("SELECT COUNT(*) FROM entries")) {
			result.next();
			return result.getInt(1);
		}
	}

	private void assertCleaned(TransactionStatus status) throws SQLException {
		assertTrue(status.isCompleted());
		assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
		for (Connection connection : connections) {
			assertTrue(connection.isClosed());
		}
	}

	private Connection trackedConnection() throws SQLException {
		Connection connection = database.getConnection();
		connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
		connection.setAutoCommit(initialAutoCommit);
		connections.add(connection);
		// H2 treats readOnly as a hint; emulate a driver that retains the flag.
		boolean[] readOnlyState = {false};
		return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
			new Class<?>[]{Connection.class}, (proxy, method, args) -> {
				switch (method.getName()) {
					case "isReadOnly" -> { return readOnlyState[0]; }
					case "setReadOnly" -> {
						boolean value = (Boolean) args[0];
						connectionEvents.add("readOnly=" + value);
						if (!value && readOnlyRestoreFailure != null) throw readOnlyRestoreFailure;
						readOnlyState[0] = value;
					}
					case "setTransactionIsolation" -> {
						int value = (Integer) args[0];
						connectionEvents.add("isolation=" + value);
						if (value == Connection.TRANSACTION_SERIALIZABLE && isolationSetupFailure != null) {
							connection.setTransactionIsolation(value);
							throw isolationSetupFailure;
						}
						if (value == Connection.TRANSACTION_READ_COMMITTED && isolationRestoreFailure != null) {
							throw isolationRestoreFailure;
						}
					}
					case "setAutoCommit" -> {
						if ((Boolean) args[0]) {
							restores++;
							if (restoreFailure != null) throw restoreFailure;
						} else if (beginFailure != null) {
							throw beginFailure;
						}
					}
					case "commit" -> {
						commits++;
						if (commitFailure != null) throw commitFailure;
					}
					case "rollback" -> {
						rollbacks++;
						if (rollbackFailure != null) throw rollbackFailure;
					}
					case "releaseSavepoint" -> {
						if (releaseSavepointFailure != null) throw releaseSavepointFailure;
					}
					case "setSavepoint" -> {
						if (savepointFailure != null) throw savepointFailure;
					}
					case "close" -> {
						connectionEvents.add("close");
						connection.close();
						if (closeFailure != null) throw closeFailure;
						return null;
					}
				}
				try {
					return method.invoke(connection, args);
				} catch (InvocationTargetException error) {
					throw error.getTargetException();
				}
			});
	}
}
