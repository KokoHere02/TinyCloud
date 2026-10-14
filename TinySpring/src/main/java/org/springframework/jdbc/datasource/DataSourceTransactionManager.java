package org.springframework.jdbc.datasource;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.List;

import javax.sql.DataSource;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.springframework.transaction.support.TransactionSynchronization.*;

/**
 * @author hch
 * @date 2026/10/9
 */
public class DataSourceTransactionManager implements PlatformTransactionManager, InitializingBean {
	private static final Log LOGGER = LogFactory.getLog(DataSourceTransactionManager.class);

	private DataSource dataSource;
	private boolean enforceReadOnly = false;

	public DataSourceTransactionManager() {
	}

	public DataSourceTransactionManager(DataSource dataSource) throws Exception {
		setDataSource(dataSource);
		afterPropertiesSet();
	}

	public DataSource getDataSource() {
		return dataSource;
	}

	public void setDataSource(DataSource dataSource) {
		this.dataSource = dataSource;
	}

	protected DataSource obtainDataSource() {
		DataSource dataSource = getDataSource();
		if (dataSource == null) {
			throw new IllegalStateException("No DataSource set");
		}
		return dataSource;
	}

	public void setEnforceReadOnly(boolean enforceReadOnly) {
		this.enforceReadOnly = enforceReadOnly;
	}

	public boolean isEnforceReadOnly() {
		return enforceReadOnly;
	}

	@Override
	public TransactionStatus getTransaction(TransactionDefinition definition) {
		TransactionDefinition def = (definition != null ? definition : TransactionDefinition.withDefaults());
		boolean readOnly = def.isReadOnly();
		int isolationLevel = def.getIsolationLevel();
		int behavior = def.getPropagationBehavior();
		int timeout = def.getTimeout();
		if (timeout < TransactionDefinition.TIMEOUT_DEFAULT) {
			throw new TransactionException("Invalid transaction timeout: " + timeout);
		}
		if (behavior != TransactionDefinition.PROPAGATION_REQUIRED
			&& behavior != TransactionDefinition.PROPAGATION_REQUIRES_NEW
			&& behavior != TransactionDefinition.PROPAGATION_NESTED
		  && behavior != TransactionDefinition.PROPAGATION_MANDATORY
			&& behavior != TransactionDefinition.PROPAGATION_NEVER
			&& behavior !=  TransactionDefinition.PROPAGATION_SUPPORTS
			&& behavior != TransactionDefinition.PROPAGATION_NOT_SUPPORTED) {
			throw new TransactionException("Unsupported propagation behavior: " + behavior);
		}
		DataSource source = obtainDataSource();
		Object resource = TransactionSynchronizationManager.getResource(source);
		ConnectionHolder existingHolder = null;
		if (resource != null) {
			if (!(resource instanceof ConnectionHolder holder) || !holder.isTransactionActive()) {
				throw new TransactionException("Bound resource is not an active JDBC transaction");
			}
			if (behavior == TransactionDefinition.PROPAGATION_NEVER) {
				throw new TransactionException("NEVER cannot participate in transactions.");
			}
			if (behavior == TransactionDefinition.PROPAGATION_REQUIRED || behavior == TransactionDefinition.PROPAGATION_MANDATORY
			|| behavior == TransactionDefinition.PROPAGATION_SUPPORTS) {
				return new JdbcTransactionStatus(
					this,
					source,
					holder,
					false,
					false,
					null,
					null,
					readOnly,
					isolationLevel);
			} else if (behavior == TransactionDefinition.PROPAGATION_NESTED) {
				try {
					Savepoint savepoint = holder.getConnection().setSavepoint();
					return new JdbcTransactionStatus(
						this,
						source,
						holder,
						false,
						false,
						null,
						savepoint,
						readOnly,
						isolationLevel);
				} catch (SQLException | RuntimeException | Error error) {
					throw new TransactionException("Could not create JDBC savepoint for nested transaction", error);
				}
			} else if (behavior == TransactionDefinition.PROPAGATION_NOT_SUPPORTED) {
					SuspendedResourcesHolder suspended = suspend(source, holder);
					return new JdbcTransactionStatus(
						this,
						source,
						null,
						false,
						false,
						suspended,
						null,
						readOnly,
						isolationLevel);
			}
			existingHolder = holder;
		} else  {
			if (behavior == TransactionDefinition.PROPAGATION_MANDATORY) {
				throw new TransactionException("MANDATORY Must join an existing transaction.");
			} else if (behavior == TransactionDefinition.PROPAGATION_NEVER
				|| behavior == TransactionDefinition.PROPAGATION_SUPPORTS
				|| behavior == TransactionDefinition.PROPAGATION_NOT_SUPPORTED) {
				return new JdbcTransactionStatus(
					this,
					source,
					null,
					false,
					false,
					null,
					null,
					readOnly,
					TransactionDefinition.ISOLATION_DEFAULT
				);
			}
		}
		// Save the outer context before binding a new connection on this thread.
		SuspendedResourcesHolder suspended = suspend(source, existingHolder);
		Connection connection = null;
		boolean resourceBound = false;
		boolean synchronizationInitialized = false;
		boolean previousReadOnly = false;
		int previousIsolation = TransactionDefinition.ISOLATION_DEFAULT;
		boolean readOnlyChanged = false;
		boolean isolationChanged = false;
		try {
			connection = source.getConnection();
			previousReadOnly = connection.isReadOnly();
			previousIsolation = connection.getTransactionIsolation();
			if (previousReadOnly != readOnly) {
				readOnlyChanged = true;
				connection.setReadOnly(readOnly);
			}
			if (isolationLevel != TransactionDefinition.ISOLATION_DEFAULT
				&& isolationLevel != previousIsolation) {
				isolationChanged = true;
				connection.setTransactionIsolation(isolationLevel);
			}
			boolean restoreAutoCommit = connection.getAutoCommit();
			if (restoreAutoCommit) {
				connection.setAutoCommit(false);
			}

			ConnectionHolder holder = new ConnectionHolder(connection, true);
			if (timeout != TransactionDefinition.TIMEOUT_DEFAULT) {
				holder.setTimeoutInSeconds(timeout);
			}
			holder.setSynchronizedWithTransaction(true);
			TransactionSynchronizationManager.bindResource(source, holder);
			resourceBound = true;
			TransactionSynchronizationManager.initSynchronization();
			synchronizationInitialized = true;
			return new JdbcTransactionStatus(
				this,
				source,
				holder,
				true,
				restoreAutoCommit,
				suspended,
				null,
				previousReadOnly,
				previousIsolation);
		} catch (SQLException | RuntimeException | Error error) {
			if (synchronizationInitialized) {
				TransactionSynchronizationManager.clearSynchronization();
			}
			if (resourceBound) {
				TransactionSynchronizationManager.unbindResourceIfPossible(source);
			}
			if (connection != null) {
				// Setters may change connection state before reporting a failure.
				if (isolationChanged) {
					try {
						connection.setTransactionIsolation(previousIsolation);
					} catch (SQLException | RuntimeException | Error restoreError) {
						error.addSuppressed(restoreError);
					}
				}
				if (readOnlyChanged) {
					try {
						connection.setReadOnly(previousReadOnly);
					} catch (SQLException | RuntimeException | Error restoreError) {
						error.addSuppressed(restoreError);
					}
				}
				try {
					connection.close();
				} catch (SQLException | RuntimeException | Error closeError) {
					error.addSuppressed(closeError);
				}
			}
			try {
				resume(source, suspended);
			} catch (RuntimeException | Error resumeError) {
				error.addSuppressed(resumeError);
			}
			throw new TransactionException("Could not begin JDBC transaction", error);
		}
	}

	public TransactionStatus getTransaction() {
		return getTransaction(null);
	}

	private SuspendedResourcesHolder suspend(DataSource source, ConnectionHolder holder) {
		List<TransactionSynchronization> synchronizations = null;
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			synchronizations = TransactionSynchronizationManager.getSynchronizations();
			int suspendedCount = 0;
			try {
				for (TransactionSynchronization synchronization : synchronizations) {
					synchronization.suspend();
					suspendedCount++;
				}
			} catch (RuntimeException | Error error) {
				for (int i = suspendedCount - 1; i >= 0; i--) {
					try {
						synchronizations.get(i).resume();
					} catch (RuntimeException | Error resumeError) {
						error.addSuppressed(resumeError);
					}
				}
				throw error;
			}
			TransactionSynchronizationManager.clearSynchronization();
		}
		if (holder != null) {
			TransactionSynchronizationManager.unbindResource(source);
		}
		return holder == null && synchronizations == null
			? null : new SuspendedResourcesHolder(synchronizations, holder);
	}

	private void resume(DataSource source, SuspendedResourcesHolder suspended) {
		if (suspended == null) {
			return;
		}
		if (suspended.connectionHolder != null) {
			TransactionSynchronizationManager.bindResource(source, suspended.connectionHolder);
		}
		if (suspended.suspendedSynchronizations != null) {
			TransactionSynchronizationManager.initSynchronization();
			Throwable failure = null;
			for (TransactionSynchronization synchronization : suspended.suspendedSynchronizations) {
				try {
					synchronization.resume();
				} catch (RuntimeException | Error error) {
					if (failure == null) {
						failure = error;
					} else {
						failure.addSuppressed(error);
					}
				} finally {
					TransactionSynchronizationManager.registerSynchronization(synchronization);
				}
			}
			if (failure != null) {
				throw new TransactionException("Could not resume transaction synchronization", failure);
			}
		}
	}

	@Override
	public void commit(TransactionStatus status) {
		JdbcTransactionStatus transaction = checkedStatus(status);
		if (transaction.holder == null) {
			transaction.setCompleted();
			resume(transaction.source, transaction.suspendedResources);
			return;
		}
		ConnectionHolder holder = transaction.getHolder();
		if (holder.hasTimeout()) {
			try {
				holder.getTimeToLiveInMillis();
			} catch (RuntimeException timeoutError) {
				// 超时检查已经将共享 holder 标记为 rollback-only。
				try {
					rollback(transaction);
				} catch (RuntimeException | Error rollbackError) {
					timeoutError.addSuppressed(rollbackError);
				}
				throw new TransactionException(
					"Transaction timed out before commit", timeoutError);
			}
		}

		if (transaction.hasSavepoint()) {
			finishSavepoint(transaction, transaction.isLocalRollbackOnly());
			return;
		}
		if (!transaction.isNewTransaction()) {
			if (transaction.isLocalRollbackOnly()) {
				transaction.holder.setRollbackOnly();
			}
			transaction.setCompleted();
			return;
		}
		boolean unexpectedRollback = !transaction.isLocalRollbackOnly() && transaction.holder.isRollbackOnly();
		finish(transaction, transaction.isRollbackOnly(), unexpectedRollback);
	}

	@Override
	public void rollback(TransactionStatus status) {
		JdbcTransactionStatus transaction = checkedStatus(status);
		if (transaction.holder == null) {
			transaction.setCompleted();
			resume(transaction.source, transaction.suspendedResources);
			return;
		}

		if (transaction.hasSavepoint()) {
			finishSavepoint(transaction, true);
			return;
		}
		if (!transaction.isNewTransaction()) {
			transaction.holder.setRollbackOnly();
			transaction.setCompleted();
			return;
		}
		finish(transaction, true, false);
	}

	private void finishSavepoint(JdbcTransactionStatus transaction, boolean rollback) {
		String operation = rollback ? "roll back to" : "release";
		try {
			Connection connection = transaction.holder.getConnection();
			if (rollback) {
				for (TransactionSynchronization synchronization :
					TransactionSynchronizationManager.getSynchronizations()) {
					synchronization.savepointRollback(transaction.getSavepoint());
				}
				connection.rollback(transaction.getSavepoint());
			}
			operation = "release";
			connection.releaseSavepoint(transaction.getSavepoint());
		} catch (SQLException | RuntimeException | Error error) {
			// A failed savepoint operation makes committing the outer transaction unsafe.
			transaction.holder.setRollbackOnly();
			throw new TransactionException("Could not " + operation
				+ " JDBC savepoint for nested transaction; outer transaction marked rollback-only", error);
		} finally {
			transaction.setCompleted();
		}
	}

	private JdbcTransactionStatus checkedStatus(TransactionStatus status) {
		if (!(status instanceof JdbcTransactionStatus transaction) || transaction.manager != this) {
			throw new IllegalArgumentException("Transaction status does not belong to this manager");
		}
		if (transaction.isCompleted()) {
			throw new IllegalStateException("Transaction is already completed");
		}
		if (transaction.thread != Thread.currentThread()) {
			throw new IllegalStateException(
				"Transaction status belongs to another thread");
		}

		if (transaction.holder != null
			&& (TransactionSynchronizationManager.getResource(transaction.source)
			!= transaction.holder
			|| !transaction.holder.isTransactionActive())) {
			throw new IllegalStateException(
				"Transaction is not active on the current thread");
		}
		return transaction;
	}

	private void finish(JdbcTransactionStatus status, boolean rollback, boolean unexpectedRollback) {
		List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
		Connection connection = status.holder.getConnection();
		TransactionException failure = null;
		boolean resolved = false;
		boolean beforeCompletionInvoked = false;
		int completionStatus = STATUS_UNKNOWN;
		try {
			boolean readOnly = connection.isReadOnly();
			if (rollback) {
				beforeCompletionInvoked = true;
				triggerBeforeCompletion(synchronizations);
				connection.rollback();
				completionStatus = STATUS_ROLLED_BACK;
			} else {
				triggerBeforeCommit(synchronizations, readOnly);
				beforeCompletionInvoked = true;
				triggerBeforeCompletion(synchronizations);
				connection.commit();
				completionStatus = STATUS_COMMITTED;
			}
			resolved = true;
			if (unexpectedRollback) {
				failure = new UnexpectedRollbackException("Transaction rolled back because a participating transaction marked it rollback-only");
			}
		} catch (SQLException | RuntimeException | Error error) {
			failure = new TransactionException(rollback
				? "Could not roll back JDBC transaction" : "Could not commit JDBC transaction", error);
			if (!rollback) {
				try {
					if (!beforeCompletionInvoked) {
						triggerBeforeCompletion(synchronizations);
					}
					connection.rollback();
					completionStatus = STATUS_ROLLED_BACK;
					resolved = true;
				} catch (SQLException | RuntimeException | Error rollbackError) {
					failure.addSuppressed(rollbackError);
				}
			}
		} finally {
			// JDBC completion is final: callback failures must never enter the rollback path.
			if (completionStatus == STATUS_COMMITTED) {
				try {
					triggerAfterCommit(synchronizations);
				} catch (RuntimeException | Error callbackError) {
					failure = new TransactionException("Transaction committed but afterCommit callback failed", callbackError);
				}
			}
			triggerAfterCompletion(synchronizations, completionStatus);
			status.setCompleted();
			TransactionSynchronizationManager.unbindResourceIfPossible(status.source);
			TransactionSynchronizationManager.clearSynchronization();
			status.holder.clear();
			status.holder.unbound();
			// Switching autoCommit to true may commit pending work. Never do it after a failed rollback.
			try {
				if (resolved) {
					try {
						if (status.restoreAutoCommit) {
							connection.setAutoCommit(true);
						}
					} catch (SQLException | RuntimeException error) {
						failure = cleanupFailure(failure, error);
					}
					try {
						connection.setTransactionIsolation(status.previousIsolation);
					} catch (SQLException | RuntimeException error) {
						failure = cleanupFailure(failure, error);
					}
					try {
						connection.setReadOnly(status.previousReadOnly);
					} catch (SQLException | RuntimeException error) {
						failure = cleanupFailure(failure, error);
					}
				}
			} catch (RuntimeException error) {
				failure = cleanupFailure(failure, error);
			} finally {
				try {
					connection.close();
				} catch (SQLException | RuntimeException error) {
					failure = cleanupFailure(failure, error);
				} finally {
					try {
						resume(status.source, status.suspendedResources);
					} catch (RuntimeException | Error error) {
						failure = cleanupFailure(failure, error);
					}
				}
			}
		}
		if (failure != null) {
			throw failure;
		}
	}

	private void triggerBeforeCommit(List<TransactionSynchronization> synchronizations ,boolean readOnly) {
		for (TransactionSynchronization synchronization : synchronizations) {
			synchronization.beforeCommit(readOnly);
		}
	}

	private void triggerAfterCommit(List<TransactionSynchronization> synchronizations) {
		for (TransactionSynchronization synchronization : synchronizations) {
			synchronization.afterCommit();
		}
	}

	private void triggerBeforeCompletion(List<TransactionSynchronization> synchronizations) {
		for (TransactionSynchronization synchronization : synchronizations) {
			try {
				synchronization.beforeCompletion();
			} catch (Throwable error) {
				LOGGER.error("Transaction beforeCompletion callback failed", error);
			}
		}
	}

	private void triggerAfterCompletion(List<TransactionSynchronization> synchronizations, int status) {
		for (TransactionSynchronization synchronization : synchronizations) {
			try {
				synchronization.afterCompletion(status);
			} catch (Throwable error) {
				LOGGER.error("Transaction afterCompletion callback failed", error);
			}
		}
	}

	private TransactionException cleanupFailure(TransactionException failure, Throwable error) {
		if (failure == null) {
			return new TransactionException("Could not clean up JDBC transaction", error);
		}
		failure.addSuppressed(error);
		return failure;
	}

	@Override
	public void afterPropertiesSet() throws Exception {
		if (getDataSource() == null) {
			throw new IllegalArgumentException("Property 'dataSource' is required");
		}
	}

	protected boolean isExistingTransaction(DataSource source) throws TransactionException {
		Object resource =
			TransactionSynchronizationManager.getResource(source);
		return resource instanceof ConnectionHolder holder
			&& holder.isTransactionActive();
	}

	protected static final class SuspendedResourcesHolder {

		private final List<TransactionSynchronization> suspendedSynchronizations;
		private final ConnectionHolder connectionHolder;

		public SuspendedResourcesHolder(
			List<TransactionSynchronization> suspendedSynchronizations,
			ConnectionHolder connectionHolder
		) {
			this.suspendedSynchronizations = suspendedSynchronizations;
			this.connectionHolder = connectionHolder;
		}

	}

	private static class JdbcTransactionStatus extends SimpleTransactionStatus {
		private final DataSourceTransactionManager manager;
		private final DataSource source;
		private final ConnectionHolder holder;
		private final boolean restoreAutoCommit;
		private final Thread thread = Thread.currentThread();
		private final SuspendedResourcesHolder suspendedResources;
		private final Savepoint savepoint;
		private final boolean previousReadOnly;
		private final int previousIsolation;

		JdbcTransactionStatus(
			DataSourceTransactionManager manager,
			DataSource source,
			ConnectionHolder holder,
			boolean newTransaction,
			boolean restoreAutoCommit,
			SuspendedResourcesHolder suspendedResources,
			Savepoint savepoint,
			boolean previousReadOnly,
			int previousIsolation
		) {
			super(newTransaction);
			this.manager = manager;
			this.source = source;
			this.holder = holder;
			this.restoreAutoCommit = restoreAutoCommit;
			this.suspendedResources = suspendedResources;
			this.savepoint = savepoint;
			this.previousReadOnly = previousReadOnly;
			this.previousIsolation = previousIsolation;
		}

		public ConnectionHolder getHolder() {
			return holder;
		}

		public Savepoint getSavepoint() {
			return savepoint;
		}

		boolean isLocalRollbackOnly() {
			return super.isRollbackOnly();
		}

		public boolean hasSavepoint() {
			return this.savepoint != null;
		}


		@Override
		public boolean isRollbackOnly() {
			return super.isRollbackOnly()
				|| (holder != null && holder.isRollbackOnly());
		}
	}

}
