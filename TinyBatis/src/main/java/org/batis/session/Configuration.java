package org.batis.session;

import java.util.HashMap;
import java.util.Map;

import javax.sql.DataSource;

import org.batis.mapping.MappedStatement;

/**
 * @author hch
 * @date 2026/9/25
 */
public class Configuration {

	private DataSource dataSource;

	private final Map<String, MappedStatement> mappedStatements
		= new HashMap<>();

	public DataSource getDataSource() {
		return dataSource;
	}

	public void setDataSource(DataSource dataSource) {
		this.dataSource = dataSource;
	}

	public void addMappedStatement(MappedStatement mappedStatement) {
		mappedStatements.put(mappedStatement.getId(), mappedStatement);
	}

	public MappedStatement getMappedStatement(String id) {
		return mappedStatements.get(id);
	}

}