package org.batis.session;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.batis.binding.MapperRegistry;
import org.batis.mapping.MappedStatement;

/**
 * @author hch
 * @date 2026/9/25
 */
public class Configuration {

	private DataSource dataSource;
	protected final MapperRegistry mapperRegistry = new MapperRegistry(this);

	private final Map<String, MappedStatement> mappedStatements
		= new HashMap<>();

	public DataSource getDataSource() {
		return dataSource;
	}

	public void setDataSource(DataSource dataSource) {
		this.dataSource = dataSource;
	}

	public void addMappedStatement(MappedStatement mappedStatement) {
		String id = mappedStatement.getId();

		if (mappedStatements.containsKey(id)) {
			throw new IllegalArgumentException(
				"Duplicate mapped statement ID: " + id);
		}
		mappedStatements.put(id, mappedStatement);
	}

	public boolean hasMapper(Class<?> type) {
		return mapperRegistry.hasMapper(type);
	}

	public <T> T getMapper(Class<T> type, SqlSession sqlSession) {
		return mapperRegistry.getMapper(type, sqlSession);
	}

	public <T> void addMapper(Class<T> type) {
		mapperRegistry.addMapper(type);
	}

	public MappedStatement getMappedStatement(String id) {
		return mappedStatements.get(id);
	}

}
