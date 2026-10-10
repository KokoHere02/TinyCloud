package org.springframework.batis.spring;

import org.batis.session.ExecutorType;
import org.batis.session.SqlSession;
import org.batis.session.SqlSessionFactory;

import org.springframework.batis.logging.Logger;
import org.springframework.batis.logging.LoggerFactory;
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

		return session;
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
		} else {
			LOGGER.debug(() -> "Closing non transactional SqlSession [" + session + "]");
			session.close();
		}
	}

	public static boolean isSqlSessionTransactional(SqlSession session, SqlSessionFactory sessionFactory) {
		var holder = (SqlSessionHolder) TransactionSynchronizationManager.getResource(sessionFactory);
		return holder != null && holder.getSqlSession() == session;
	}


}