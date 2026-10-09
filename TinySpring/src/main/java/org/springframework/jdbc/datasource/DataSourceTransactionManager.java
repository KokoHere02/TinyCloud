package org.springframework.jdbc.datasource;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @author hch
 * @date 2026/10/9
 */
public class DataSourceTransactionManager implements PlatformTransactionManager, InitializingBean {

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
	public TransactionStatus getTransaction() {
		DataSource source = obtainDataSource();
		Object resource = TransactionSynchronizationManager.getResource(source);
		if (resource != null) {
			if (!(resource instanceof ConnectionHolder holder) || !holder.isTransactionActive()) {
				throw new TransactionException("Bound resource is not an active JDBC transaction");
			}
			return new JdbcTransactionStatus(this, source, holder, false, false);
		}

		Connection connection = null;
		try {
			connection = source.getConnection();
			boolean restoreAutoCommit = connection.getAutoCommit();
			if (restoreAutoCommit) {
				connection.setAutoCommit(false);
			}
			ConnectionHolder holder = new ConnectionHolder(connection, true);
			holder.setSynchronizedWithTransaction(true);
			TransactionSynchronizationManager.bindResource(source, holder);
			return new JdbcTransactionStatus(this, source, holder, true, restoreAutoCommit);
		} catch (SQLException | RuntimeException error) {
			if (connection != null) {
				try {
					connection.close();
				} catch (SQLException | RuntimeException closeError) {
					error.addSuppressed(closeError);
				}
			}
			throw new TransactionException("Could not begin JDBC transaction", error);
		}
	}

	@Override
	public void commit(TransactionStatus status) {
		JdbcTransactionStatus transaction = checkedStatus(status);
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
		if (!transaction.isNewTransaction()) {
			transaction.holder.setRollbackOnly();
			transaction.setCompleted();
			return;
		}
		finish(transaction, true, false);
	}

	private JdbcTransactionStatus checkedStatus(TransactionStatus status) {
		if (!(status instanceof JdbcTransactionStatus transaction) || transaction.manager != this) {
			throw new IllegalArgumentException("Transaction status does not belong to this manager");
		}
		if (transaction.isCompleted()) {
			throw new IllegalStateException("Transaction is already completed");
		}
		if (transaction.thread != Thread.currentThread()
			|| TransactionSynchronizationManager.getResource(transaction.source) != transaction.holder
			|| !transaction.holder.isTransactionActive()) {
			throw new IllegalStateException("Transaction is not active on the current thread");
		}
		return transaction;
	}

	private void finish(JdbcTransactionStatus status, boolean rollback, boolean unexpectedRollback) {
		Connection connection = status.holder.getConnection();
		TransactionException failure = null;
		boolean resolved = false;
		try {
			if (rollback) {
				connection.rollback();
			} else {
				connection.commit();
			}
			resolved = true;
			if (unexpectedRollback) {
				failure = new UnexpectedRollbackException("Transaction rolled back because a participating transaction marked it rollback-only");
			}
		} catch (SQLException | RuntimeException error) {
			failure = new TransactionException(rollback
				? "Could not roll back JDBC transaction" : "Could not commit JDBC transaction", error);
			if (!rollback) {
				try {
					connection.rollback();
					resolved = true;
				} catch (SQLException | RuntimeException rollbackError) {
					failure.addSuppressed(rollbackError);
				}
			}
		} finally {
			status.setCompleted();
			TransactionSynchronizationManager.unbindResourceIfPossible(status.source);
			status.holder.clear();
			status.holder.unbound();
			// Switching autoCommit to true may commit pending work. Never do it after a failed rollback.
			try {
				if (resolved && status.restoreAutoCommit) {
					connection.setAutoCommit(true);
				}
			} catch (SQLException | RuntimeException error) {
				failure = cleanupFailure(failure, error);
			} finally {
				try {
					connection.close();
				} catch (SQLException | RuntimeException error) {
					failure = cleanupFailure(failure, error);
				}
			}
		}
		if (failure != null) {
			throw failure;
		}
	}

	private TransactionException cleanupFailure(TransactionException failure, Exception error) {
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

	private static class JdbcTransactionStatus extends SimpleTransactionStatus {
		private final DataSourceTransactionManager manager;
		private final DataSource source;
		private final ConnectionHolder holder;
		private final boolean restoreAutoCommit;
		private final Thread thread = Thread.currentThread();

		JdbcTransactionStatus(DataSourceTransactionManager manager, DataSource source,
			ConnectionHolder holder, boolean newTransaction, boolean restoreAutoCommit) {
			super(newTransaction);
			this.manager = manager;
			this.source = source;
			this.holder = holder;
			this.restoreAutoCommit = restoreAutoCommit;
		}

		boolean isLocalRollbackOnly() {
			return super.isRollbackOnly();
		}

		@Override
		public boolean isRollbackOnly() {
			return super.isRollbackOnly() || holder.isRollbackOnly();
		}
	}

}
