package org.batis.session.defaults;


import org.batis.Executor;
import org.batis.mapping.MappedStatement;
import org.batis.session.Configuration;
import org.batis.session.SqlSession;

/**
 * @author hch
 * @date 2026/9/25
 */
public class DefaultSqlSession implements SqlSession {

	private final Configuration configuration;
	private final Executor executor;

	public DefaultSqlSession(Configuration configuration, Executor executor) {
		this.configuration = configuration;
		this.executor = executor;
	}

	@Override
	public <T> T selectOne(String statement) {
		MappedStatement mappedStatement = configuration.getMappedStatement(statement);
		Object result = executor.query(mappedStatement, null);
		return (T) result;
	}

	@Override
	public <T> T selectOne(String statement, Object parameter) {
		MappedStatement mappedStatement = configuration.getMappedStatement(statement);
		Object result = executor.query(mappedStatement, parameter);
		return (T) result;
	}

	@Override
	public <T> T getMapper(Class<T> type) {
		if (!type.isInterface()) {
			throw new IllegalArgumentException("Mapper 必须是接口");
		}

		return configuration.getMapper(type, this);
	}

}