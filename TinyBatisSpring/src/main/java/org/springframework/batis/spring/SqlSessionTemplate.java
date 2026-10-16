package org.springframework.batis.spring;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.UndeclaredThrowableException;
import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import org.batis.session.Configuration;
import org.batis.session.ExecutorType;
import org.batis.session.SqlSession;
import org.batis.session.SqlSessionFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.support.SQLExceptionTranslator;
import org.springframework.jdbc.support.SQLStateSQLExceptionTranslator;

import static java.lang.reflect.Proxy.*;

/**
 * @author hch
 * @date 2026/10/9
 */
public class SqlSessionTemplate implements SqlSession {

	private final SqlSessionFactory sqlSessionFactory;
	private final SqlSession sqlSessionProxy;
	private final SQLExceptionTranslator exceptionTranslator = new SQLStateSQLExceptionTranslator();
	private final ExecutorType executorType;

	public SqlSessionTemplate(SqlSessionFactory factory) {
		this(factory, ExecutorType.SIMPLE);
	}

	public SqlSessionTemplate(SqlSessionFactory sqlSessionFactory, ExecutorType executorType) {
		this.sqlSessionFactory = sqlSessionFactory;
		if (executorType != ExecutorType.SIMPLE) {
			throw new IllegalArgumentException(
				"Unsupported ExecutorType: " + executorType);
		}
		this.executorType = executorType;
		this.sqlSessionProxy = (SqlSession) newProxyInstance(
			SqlSessionFactory.class.getClassLoader(),
			new Class[]{SqlSession.class},
			new SqlSessionInterceptor()
		);
	}

	public SqlSessionFactory getSqlSessionFactory() {
		return sqlSessionFactory;
	}

	@Override
	public <T> T selectOne(String statement) {
		return sqlSessionProxy.selectOne(statement);
	}

	@Override
	public <T> T selectOne(String statement, Object parameter) {
		return sqlSessionProxy.selectOne(statement, parameter);
	}

	@Override
	public <T> List<T> selectList(String statement, Object parameter) {
		return sqlSessionProxy.selectList(statement, parameter);
	}

	@Override
	public <T> T getMapper(Class<T> type) {
		return getConfiguration().getMapper(type, this);
	}

	@Override
	public Configuration getConfiguration() {
		return sqlSessionFactory.getConfiguration();
	}

	@Override
	public void commit() {
		throw new UnsupportedOperationException("Manual commit is not allowed over a Spring managed SqlSession");
	}

	@Override
	public void commit(boolean force) {
		throw new UnsupportedOperationException("Manual commit is not allowed over a Spring managed SqlSession");
	}

	@Override
	public void rollback() {
		throw new UnsupportedOperationException("Manual rollback is not allowed over a Spring managed SqlSession");
	}

	@Override
	public void rollback(boolean force) {
		throw new UnsupportedOperationException("Manual rollback is not allowed over a Spring managed SqlSession");

	}

	@Override
	public void close() {
		throw new UnsupportedOperationException("Manual close is not allowed over a Spring managed SqlSession");

	}

	@Override
	public int insert(String statement, Object parameter) {
		return sqlSessionProxy.insert(statement, parameter);
	}

	@Override
	public int update(String statement, Object parameter) {
		return sqlSessionProxy.update(statement, parameter);
	}

	@Override
	public int delete(String statement) {
		return sqlSessionProxy.delete(statement);
	}

	@Override
	public int delete(String statement, Object parameter) {
		return sqlSessionProxy.delete(statement, parameter);
	}

	@Override
	public void clearLocalCache() {
		throw new UnsupportedOperationException("Manual clearLocalCache is not allowed over a Spring managed SqlSession");
	}

	private class SqlSessionInterceptor implements InvocationHandler {
		@Override
		public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
			SqlSession sqlSession =
				SqlSessionUtils.getSqlSession(sqlSessionFactory, executorType);
			Throwable failure = null;
			try {
				Object result = method.invoke(sqlSession, args);
				if (!SqlSessionUtils.isSqlSessionTransactional(sqlSession, sqlSessionFactory)) {
					sqlSession.commit(true);
				}
				return result;
			} catch (Throwable t) {
				failure = translateException(unwrapThrowable(t), "SqlSession." + method.getName());
				throw failure;
			} finally {
				try {
					SqlSessionUtils.closeSqlSession(sqlSession, sqlSessionFactory);
				} catch (Throwable closeError) {
					closeError = translateException(unwrapThrowable(closeError), "Could not close SqlSession");
					if (failure == null) {
						throw closeError;
					}
					if (closeError != failure) {
						failure.addSuppressed(closeError);
					}
				}
			}
		}

	}

	private Throwable translateException(Throwable failure, String task) {
		if (failure instanceof DataAccessException || failure instanceof Error) {
			return failure;
		}
		Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
		for (Throwable cause = failure; cause != null && visited.add(cause); cause = cause.getCause()) {
			if (cause instanceof SQLException sqlException) {
				DataAccessException translated = exceptionTranslator.translate(task + ": " + failure.getMessage(), sqlException);
				for (Throwable suppressed : failure.getSuppressed()) {
					translated.addSuppressed(suppressed);
				}
				return translated;
			}
		}
		return failure;
	}

	private static Throwable unwrapThrowable(Throwable unwrapped) {
		if (unwrapped instanceof InvocationTargetException) {
			unwrapped = ((InvocationTargetException) unwrapped).getTargetException();
		} else if (unwrapped instanceof UndeclaredThrowableException) {
			unwrapped = ((UndeclaredThrowableException) unwrapped).getUndeclaredThrowable();
		}
		return unwrapped;
	}

}
