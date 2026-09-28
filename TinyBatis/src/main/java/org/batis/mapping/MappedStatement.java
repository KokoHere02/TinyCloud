package org.batis.mapping;

/**
 * @author hch
 * @date 2026/9/25
 */
public class MappedStatement {

	private String id;
	private String sql;
	private Class<?> resultType;
	private SqlCommandType sqlCommandType = SqlCommandType.UNKNOWN;

	public MappedStatement() {
	}

	public MappedStatement(String id, String sql, Class<?> resultType) {
		this.id = id;
		this.sql = sql;
		this.resultType = resultType;
	}

	public MappedStatement(String id, String sql, Class<?> resultType, SqlCommandType sqlCommandType) {
		this.id = id;
		this.sql = sql;
		this.resultType = resultType;
		this.sqlCommandType = sqlCommandType;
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