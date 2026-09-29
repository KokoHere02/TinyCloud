package org.batis.mapping;

import org.batis.builder.StaticSqlSource;

/**
 * @author hch
 * @date 2026/9/25
 */
public class MappedStatement {

	private String id;
	private String sql;
	private Class<?> resultType;
	private SqlSource sqlSource;
	private SqlCommandType sqlCommandType = SqlCommandType.UNKNOWN;

	public MappedStatement() {
	}

	public MappedStatement(String id, String sql, Class<?> resultType) {
		this.id = id;
		this.resultType = resultType;
		setSql(sql);
	}

	public MappedStatement(String id, String sql, Class<?> resultType, SqlCommandType sqlCommandType) {
		this(id, sql, resultType);
		this.sqlCommandType = sqlCommandType;
	}

	public SqlSource getSqlSource() {
		return sqlSource;
	}

	public void setSqlSource(SqlSource sqlSource) {
		this.sqlSource = sqlSource;
	}

	public String getId() {
		return id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public String getSql() {
		return sql;
	}

	public void setSql(String sql) {
		this.sql = sql;
		this.sqlSource = new StaticSqlSource(sql);
	}

	public Class<?> getResultType() {
		return resultType;
	}

	public void setResultType(Class<?> resultType) {
		this.resultType = resultType;
	}

	public SqlCommandType getSqlCommandType() {
		return sqlCommandType;
	}

	public void setSqlCommandType(SqlCommandType sqlCommandType) {
		this.sqlCommandType = sqlCommandType;
	}

}