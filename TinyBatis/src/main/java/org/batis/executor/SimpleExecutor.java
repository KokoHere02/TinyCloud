package org.batis.executor;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.batis.cache.CacheKey;
import org.batis.exception.PersistenceException;
import org.batis.executor.parameter.ParameterValueResolver;
import org.batis.executor.statement.PreparedStatementHandler;
import org.batis.executor.statement.StatementHandler;
import org.batis.mapping.BoundSql;
import org.batis.mapping.MappedStatement;
import org.batis.mapping.ParameterMapping;
import org.batis.scripting.PropertyAccessor;
import org.batis.session.Configuration;
import org.batis.transaction.Transaction;

/**
 * @author hch
 * @date 2026/9/25
 */
public class SimpleExecutor implements Executor {

	private Transaction transaction;
	private final Configuration configuration;
	private boolean closed;
	private final Map<CacheKey, List<?>> localCache = new HashMap<>();

	public SimpleExecutor(Configuration configuration, Transaction transaction) {
		this.configuration = configuration;
		this.transaction = transaction;
	}

	@Override
	public int update(MappedStatement mappedStatement, Object parameter) {
		if (closed) {
			throw new IllegalStateException("Executor has been shut down.");
		}
		BoundSql boundSql = mappedStatement.getSqlSource().getBoundSql(parameter);
		List<Object> values = ParameterValueResolver.resolve(boundSql);
		Connection conn = null;
		try {
			conn = transaction.getConnection();
		} catch (SQLException e) {
			throw new PersistenceException("Could not obtain JDBC connection for statement " + mappedStatement.getId(), e);
		}
		StatementHandler handler = new PreparedStatementHandler(mappedStatement, boundSql, values, configuration.getTypeHandlerRegistry(), parameter);

		clearLocalCache();

		try (PreparedStatement prepare = handler.prepare(conn)){
			handler.parameterize(prepare);
			applyTransactionTimeout(prepare);
			return handler.update(prepare);
		} catch (Exception e) {
			throw new PersistenceException("Failed to execute update " + mappedStatement.getId() + "; SQL: " + boundSql.getSql(), e);
		}
	}

	@Override
	public <T> List<T> query(MappedStatement mappedStatement, Object parameter) {
		if (closed) {
			throw new IllegalStateException("Executor has been shut down.");
		}

		BoundSql boundSql = mappedStatement.getSqlSource().getBoundSql(parameter);
		List<Object> values = ParameterValueResolver.resolve(boundSql);
		CacheKey key = new CacheKey(
			mappedStatement.getId(),
			boundSql.getSql(),
			values
		);
		try {
			transaction.getTimeout();
		} catch (SQLException e) {
			throw new PersistenceException("Could not check transaction timeout for statement " + mappedStatement.getId(), e);
		}
		if (localCache.containsKey(key)) {
			return (List<T>) localCache.get(key);
		}

		Connection conn = null;
		try {
			conn = transaction.getConnection();
		} catch (SQLException e) {
			throw new PersistenceException("Could not obtain JDBC connection for statement " + mappedStatement.getId(), e);
		}
		StatementHandler handler = new PreparedStatementHandler(mappedStatement, boundSql, values, configuration.getTypeHandlerRegistry(), parameter);
		try (
			PreparedStatement preparedStatement = handler.prepare(conn);
			) {
			handler.parameterize(preparedStatement);
			applyTransactionTimeout(preparedStatement);
			List<T> result = handler.query(preparedStatement);
			localCache.put(key, result);
			return result;
		} catch (Exception  e) {
			throw new PersistenceException("Failed to execute query or map results for " + mappedStatement.getId() + "; SQL: " + boundSql.getSql(), e);
		}
	}

	@Override
	public void close(boolean forceRollback) {
		if (closed) {
			return;
		}
		try {
			try {
				rollback(forceRollback);
			} finally {
				if (transaction != null) {
					transaction.close();
				}
			}
		} catch (SQLException e) {
			throw new PersistenceException("Failed to close the transaction connection", e);
		} finally {
			clearLocalCache();
			closed = true;
		}
	}

	@Override
	public void commit(boolean required) throws SQLException {
		if (closed) {
			throw new IllegalStateException("Cannot commit, transaction is already closed");
		}
		clearLocalCache();
		if (required) {
			transaction.commit();
		}
	}

	@Override
	public boolean isClosed() {
		return closed;
	}

	@Override
	public void rollback(boolean required) throws SQLException {
		if (!closed) {
			clearLocalCache();
			if (required) {
				transaction.rollback();
			}
		}
	}
	@Override
	public void clearLocalCache() {
		localCache.clear();
	}

	private void applyTransactionTimeout(PreparedStatement statement) throws SQLException {
		Integer timeout = transaction.getTimeout();
		if (timeout != null) {
			statement.setQueryTimeout(timeout);
		}
	}
}
