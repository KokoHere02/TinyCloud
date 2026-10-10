package org.springframework.batis.spring;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.UndeclaredThrowableException;
import java.util.List;

import org.batis.session.Configuration;
import org.batis.session.ExecutorType;
import org.batis.session.SqlSession;
import org.batis.session.SqlSessionFactory;

import static java.lang.reflect.Proxy.*;

/**
 * @author hch
 * @date 2026/10/9
 */
public class SqlSessionTemplate implements SqlSession {

	private final SqlSessionFactory sqlSessionFactory;
	private final SqlSession sqlSessionProxy;


	public SqlSessionTemplate(SqlSessionFactory sqlSessionFactory) {
		this.sqlSessionFactory = sqlSessionFactory;
		this.sqlSessionProxy = (SqlSession) newProxyInstance(
			SqlSessionFactory.class.getClassLoader(),
			new Class[]{SqlSession.class},
			new SqlSessionInterceptor()
		);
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
				SqlSessionUtils.getSqlSession(sqlSessionFactory, ExecutorType.SIMPLE);
			Throwable failure = null;
			try {
				Object result = method.invoke(sqlSession, args);
				if (!SqlSessionUtils.isSqlSessionTransactional(sqlSession, sqlSessionFactory)) {
					sqlSession.commit(true);
				}
				return result;
			} catch (Throwable t) {
				failure = unwrapThrowable(t);
				throw failure;
			} finally {
				try {
					SqlSessionUtils.closeSqlSession(sqlSession, sqlSessionFactory);
				} catch (Throwable closeError) {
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

	private static Throwable unwrapThrowable(Throwable unwrapped) {
		if (unwrapped instanceof InvocationTargetException) {
			unwrapped = ((InvocationTargetException) unwrapped).getTargetException();
		} else if (unwrapped instanceof UndeclaredThrowableException) {
			unwrapped = ((UndeclaredThrowableException) unwrapped).getUndeclaredThrowable();
		}
		return unwrapped;
	}

}
