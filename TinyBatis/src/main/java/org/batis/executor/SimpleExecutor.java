package org.batis.executor;

import java.lang.reflect.Field;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.batis.Executor;
import org.batis.executor.parameter.ParameterHandler;
import org.batis.mapping.BoundSql;
import org.batis.mapping.MappedStatement;
import org.batis.mapping.SqlParser;
import org.batis.scripting.defaults.DefaultParameterHandler;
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
		try (PreparedStatement statement =
			     conn.prepareStatement(boundSql.getSql()) ) {
			new DefaultParameterHandler(boundSql).setParameters(statement);
			return statement.executeUpdate();
		} catch (SQLException e) {
			throw new RuntimeException("Failed to execute update.", e);
		}
	}

	@Override
	public <T> List<T> query(MappedStatement mappedStatement, Object parameter) {
		if (closed) {
			throw new IllegalStateException("Executor has been shut down.");
		}

		String sql = mappedStatement.getSql();
		Class<?> resultType = mappedStatement.getResultType();

		BoundSql boundSql = SqlParser.parse(sql, parameter);
		Connection conn = null;
		try {
			conn = transaction.getConnection();
		} catch (SQLException e) {
			throw new RuntimeException(e);
		}
		try (
			PreparedStatement preparedStatement = conn.prepareStatement(boundSql.getSql());
			) {

			ParameterHandler parameterHandler = new DefaultParameterHandler(boundSql);
			parameterHandler.setParameters(preparedStatement);

			try ( ResultSet resultSet = preparedStatement.executeQuery() ) {
				List<T> queryResult = new ArrayList<>();
				while (resultSet.next()) {
					queryResult.add((T) mapRow(resultSet, resultType));
				}
				return queryResult;
			}

		} catch (Exception  e) {
			throw new RuntimeException("Failed to execute query or map results.", e);
		}
	}

	private Object mapRow(ResultSet resultSet, Class<?> resultType) throws Exception {
		if (DefaultParameterHandler.SimpleTypes.isSimpleType(resultType)) {
			Class<?> targetType = resultType;
			if (resultType == long.class) {
				targetType = Long.class;
			} else if (resultType == int.class) {
				targetType = Integer.class;
			} else if (resultType == boolean.class) {
				targetType = Boolean.class;
			}
			Object value = resultSet.getObject(1, targetType);
			if (value == null && resultType.isPrimitive()) {
				throw new IllegalArgumentException(
					"SQL NULL cannot be mapped to " + resultType.getName());
			}
			return value;
		}
		Object result = resultType.getDeclaredConstructor().newInstance();
		ResultSetMetaData metaData = resultSet.getMetaData();
		int columnCount = metaData.getColumnCount();
		for (int i = 1; i <= columnCount; i++) {
			String columnLabel = metaData.getColumnLabel(i);
			Object value = resultSet.getObject(i);
			Field field = resultType.getDeclaredField(columnLabel);
			field.setAccessible(true);
			field.set(result, value);
		}
		return result;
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