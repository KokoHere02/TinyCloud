package org.batis.session.defaults;


import java.util.List;

import javax.imageio.metadata.IIOInvalidTreeException;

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
		MappedStatement mappedStatement = configuration.getMappedStatement(statement);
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

}