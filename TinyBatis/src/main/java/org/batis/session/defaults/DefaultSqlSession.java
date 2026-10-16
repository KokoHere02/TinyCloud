package org.batis.session.defaults;


import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;

import org.batis.executor.Executor;
import org.batis.exception.PersistenceException;
import org.batis.mapping.MappedStatement;
import org.batis.mapping.SqlCommandType;
import org.batis.session.Configuration;
import org.batis.session.SqlSession;

/**
 * @author hch
 * @date 2026/9/25
 */
public class DefaultSqlSession implements SqlSession {

	private final Configuration configuration;
	private final Executor executor;
	private final boolean autoCommit;
	private boolean dirty;

	public DefaultSqlSession(Configuration configuration, Executor executor, boolean autoCommit) {
		this.configuration = configuration;
		this.executor = executor;
		this.autoCommit = autoCommit;
		this.dirty = false;
	}
	public DefaultSqlSession(Configuration configuration, Executor executor) {
		this(configuration, executor, false);
	}

	@Override
	public <T> T selectOne(String statement) {
		return this.selectOne(statement, null);
	}

	@Override
	public <T> T selectOne(String statement, Object parameter) {
		List<T> result = this.selectList(statement, parameter);
		if (result.size() == 1) {
			return result.get(0);
		}
		if (result.size() > 1) {
			throw new IllegalArgumentException(
				"Expected one result (or null) to be returned by selectOne(), but found: " + result.size());
		} else {
			return null;
		}
	}

	@Override
	public <T> List<T> selectList(String statement, Object parameter) {
		MappedStatement mappedStatement = getValidatedStatement(statement,SqlCommandType.SELECT);
		List<T> result = executor.query(mappedStatement, parameter);
		return result;
	}

	@Override
	public <T> T getMapper(Class<T> type) {
		if (!type.isInterface()) {
			throw new IllegalArgumentException("Mapper 必须是接口");
		}

		return configuration.getMapper(type, this);
	}

	@Override
	public Configuration getConfiguration() {
		return configuration;
	}

	@Override
	public void commit() {
		commit(false);
	}

	@Override
	public void commit(boolean force) {
		try {
			executor.commit(isCommitOrRollbackRequired(force));
			dirty = false;
		} catch (SQLException e) {
			throw new PersistenceException("Could not commit SqlSession transaction", e);
		}
	}

	@Override
	public void rollback() {
		rollback(false);
	}

	@Override
	public void rollback(boolean force) {
		try {
			executor.rollback(isCommitOrRollbackRequired(force));
			dirty = false;
		} catch (SQLException e) {
			throw new PersistenceException("Could not roll back SqlSession transaction", e);
		}
	}

	@Override
	public void close() {
		executor.close(isCommitOrRollbackRequired(false));
	}

	@Override
	public int insert(String statement, Object parameter) {
		return update(statement, parameter);
	}

	@Override
	public int update(String statement, Object parameter) {
		try {
			dirty = true;
			MappedStatement mappedStatement = getValidatedStatement(
				statement,
				SqlCommandType.INSERT,
				SqlCommandType.UPDATE,
				SqlCommandType.DELETE
			);
			return executor.update(mappedStatement, parameter);
		} catch (PersistenceException e) {
			throw e;
		} catch (Exception e) {
			throw new PersistenceException("Could not update mapped statement " + statement, e);
		}
	}

	@Override
	public int delete(String statement) {
		return update(statement, null);
	}

	@Override
	public int delete(String statement, Object parameter) {
		return update(statement, parameter);
	}

	@Override
	public void clearLocalCache() {
		executor.clearLocalCache();
	}

	private MappedStatement getValidatedStatement(
		String statementId,
		SqlCommandType... allowedTypes
	) {
		MappedStatement statement = configuration.getMappedStatement(statementId);
		if (statement == null) {
			throw new IllegalArgumentException(
				"Mapped statement not found: " + statementId);
		}
		SqlCommandType actualType = statement.getSqlCommandType();
		for (SqlCommandType allowedType : allowedTypes) {
			if (actualType == allowedType) {
				return statement;
			}
		}
		throw new IllegalArgumentException(
			"SQL command type mismatch: statement=" + statementId
				+ ", expected=" + Arrays.toString(allowedTypes)
				+ ", actual=" + actualType);
	}

	private boolean isCommitOrRollbackRequired(boolean force) {
		return !autoCommit && dirty || force;
	}
}
