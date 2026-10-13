package org.springframework.batis.spring;

import org.batis.session.ExecutorType;
import org.batis.session.SqlSession;
import org.batis.session.SqlSessionFactory;

import org.springframework.batis.logging.Logger;
import org.springframework.batis.logging.LoggerFactory;
import org.springframework.batis.transaction.SpringManagedTransactionFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @author hch
 * @date 2026/10/10
 */
public final class SqlSessionUtils {
	private static final Logger LOGGER = LoggerFactory.getLogger(SqlSessionUtils.class);

	private SqlSessionUtils() {
	}

	public static SqlSession getSqlSession(
		SqlSessionFactory sessionFactory,
		ExecutorType executorType
	) {
		var holder = (SqlSessionHolder) TransactionSynchronizationManager.getResource(sessionFactory);
		var session = sessionHolder(executorType, holder);
		if (session != null) {
			return session;
		}

		session = sessionFactory.openSession();
		try {
			registerSessionHolder(sessionFactory, executorType, session);
			return session;
		} catch (RuntimeException | Error failure) {
			try {
				session.close();
			} catch (Throwable closeError) {
				if (closeError != failure) {
					failure.addSuppressed(closeError);
				}
			}
			throw failure;
		}
	}

	private static SqlSession sessionHolder(ExecutorType executorType, SqlSessionHolder holder) {
		SqlSession session = null;
		if (holder != null && holder.isSynchronizedWithTransaction()) {
			if (holder.getExecutorType() != executorType) {
				throw new IllegalArgumentException(
					"Cannot change the ExecutorType when there is an existing transaction");
			}

			holder.requested();

			session = holder.getSqlSession();
		}
		return session;
	}

	public static void closeSqlSession(
		SqlSession session,
		SqlSessionFactory sessionFactory
	) {
		var holder = (SqlSessionHolder) TransactionSynchronizationManager.getResource(sessionFactory);

		if (holder != null && holder.getSqlSession() == session) {
			LOGGER.debug(() -> "Releasing transactional SqlSession [" + session + "]");
			holder.released();
		}
		else {
			LOGGER.debug(() -> "Closing non transactional SqlSession [" + session + "]");
			session.close();
		}
	}

	private static void registerSessionHolder(
		SqlSessionFactory sqlSessionFactory,
		ExecutorType executorType,
		SqlSession sqlSession
	) {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			return;
		}

		if (!(sqlSessionFactory.getConfiguration().getTransactionFactory()
			instanceof SpringManagedTransactionFactory)) {
			throw new IllegalStateException(
				"Transaction synchronization requires SpringManagedTransactionFactory");
		}

		SqlSessionHolder holder = new SqlSessionHolder(sqlSession, executorType);
		TransactionSynchronizationManager.bindResource(sqlSessionFactory, holder);
		TransactionSynchronizationManager
			.registerSynchronization(new SqlSessionSynchronization(holder, sqlSessionFactory));

		holder.setSynchronizedWithTransaction(true);
		holder.requested();

	}

	public static boolean isSqlSessionTransactional(SqlSession session, SqlSessionFactory sessionFactory) {
		var holder = (SqlSessionHolder) TransactionSynchronizationManager.getResource(sessionFactory);
		return holder != null && holder.getSqlSession() == session;
	}

	private static final class SqlSessionSynchronization implements TransactionSynchronization {
		private final SqlSessionHolder holder;

		private final SqlSessionFactory sessionFactory;

		private boolean holderActive = true;

		public SqlSessionSynchronization(SqlSessionHolder holder, SqlSessionFactory sessionFactory) {
			this.holder = holder;
			this.sessionFactory = sessionFactory;
		}

		@Override
		public void suspend() {
			if (this.holderActive) {
				LOGGER.debug(() -> "Transaction synchronization suspending SqlSession [" + this.holder.getSqlSession() + "]");
				TransactionSynchronizationManager.unbindResource(this.sessionFactory);
			}
		}

		@Override
		public void resume() {
			if (this.holderActive) {
				LOGGER.debug(() -> "Transaction synchronization resuming SqlSession [" + this.holder.getSqlSession() + "]");
				TransactionSynchronizationManager.bindResource(this.sessionFactory, this.holder);
			}
		}

		@Override
		public void beforeCommit(boolean readOnly) {
			try {
				this.holder.getSqlSession().commit();
			} catch (Exception e) {
				throw e;
			}
		}

		@Override
		public void beforeCompletion() {
			if (!this.holder.isOpen()) {
				TransactionSynchronizationManager.unbindResource(sessionFactory);
				this.holderActive = false;
				this.holder.getSqlSession().close();
			}
		}

		@Override
		public void afterCompletion(int status) {
			try {
				if (this.holderActive) {
					this.holderActive = false;
					TransactionSynchronizationManager.unbindResource(sessionFactory);
					this.holder.getSqlSession().close();
				}
			} finally {
				this.holder.reset();
			}
		}

		@Override
		public void savepointRollback(Object savepoint) {
			if (holderActive) {
				holder.getSqlSession().clearLocalCache();
			}
		}

	}

}