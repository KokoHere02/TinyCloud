package org.batis.executor;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

import org.batis.executor.statement.PreparedStatementHandler;
import org.batis.executor.statement.StatementHandler;
import org.batis.mapping.BoundSql;
import org.batis.mapping.MappedStatement;
import org.batis.mapping.SqlParser;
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

	public SimpleExecutor(Configuration configuration, Transaction transaction) {
		this.configuration = configuration;
		this.transaction = transaction;
	}

	@Override
	public int update(MappedStatement mappedStatement, Object parameter) {
		if (closed) {
			throw new IllegalStateException("Executor has been shut down.");
		}
		BoundSql boundSql = SqlParser.parse(mappedStatement.getSql(), parameter);
		Connection conn = null;
		try {
			conn = transaction.getConnection();
		} catch (SQLException e) {
			throw new RuntimeException(e);
		}
		StatementHandler handler = new PreparedStatementHandler(mappedStatement, boundSql);

		try (PreparedStatement prepare = handler.prepare(conn)){
			handler.parameterize(prepare);
			return handler.update(prepare);
		} catch (SQLException e) {
			throw new RuntimeException("Failed to execute update."  + mappedStatement.getId(), e);
		}
	}

	@Override
	public <T> List<T> query(MappedStatement mappedStatement, Object parameter) {
		if (closed) {
			throw new IllegalStateException("Executor has been shut down.");
		}

		String sql = mappedStatement.getSql();

		BoundSql boundSql = SqlParser.parse(sql, parameter);
		Connection conn = null;
		try {
			conn = transaction.getConnection();
		} catch (SQLException e) {
			throw new RuntimeException(e);
		}
		StatementHandler handler = new PreparedStatementHandler(mappedStatement, boundSql);
		try (
			PreparedStatement preparedStatement = handler.prepare(conn);
			) {
			handler.parameterize(preparedStatement);
			return handler.query(preparedStatement);
		} catch (Exception  e) {
			throw new RuntimeException("Failed to execute query or map results.", e);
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
			throw new RuntimeException("Failed to close the transaction connection.", e);
		} finally {
			closed = true;
		}
	}

	@Override
	public void commit(boolean required) throws SQLException {
		if (closed) {
			throw new RuntimeException("Cannot commit, transaction is already closed");
		}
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
		if (!closed && required) {
			transaction.rollback();
		}
	}

}