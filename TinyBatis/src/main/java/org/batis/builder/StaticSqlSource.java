package org.batis.builder;

import org.batis.mapping.BoundSql;
import org.batis.mapping.SqlParser;
import org.batis.mapping.SqlSource;

/**
 * @author hch
 * @date 2026/9/29
 */
public class StaticSqlSource implements SqlSource {

	private final String sql;

	public StaticSqlSource(String sql) {
		this.sql = sql;
	}

	@Override
	public BoundSql getBoundSql(Object parameterObject) {
		return SqlParser.parse(sql, parameterObject);
	}

}