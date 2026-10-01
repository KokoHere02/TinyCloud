package org.batis.mapping;

import org.batis.builder.StaticSqlSource;

/**
 * @author hch
 * @date 2026/9/25
 */
public class MappedStatement {

	private String id;
	private Class<?> resultType;
	private SqlSource sqlSource;
	private ResultMap resultMap;
	private Boolean useGeneratedKeys;
	private String keyProperty;
	private SqlCommandType sqlCommandType = SqlCommandType.UNKNOWN;

	public MappedStatement() {
	}

	public MappedStatement(String id, String sql, Class<?> resultType) {
		this.id = id;
		this.resultType = resultType;
		this.sqlSource = new StaticSqlSource(sql);
	}

	public MappedStatement(String id, SqlSource sqlSource, Class<?> resultType, SqlCommandType sqlCommandType) {
		this.id = id;
		this.resultType = resultType;
		this.sqlSource = sqlSource;
		this.sqlCommandType = sqlCommandType;
	}

	public MappedStatement(String id, String sql, Class<?> resultType, SqlCommandType sqlCommandType) {
		this(id, sql, resultType);
		this.sqlCommandType = sqlCommandType;
	}

	public Boolean getUseGeneratedKeys() {
		return useGeneratedKeys;
	}

	public void setUseGeneratedKeys(Boolean useGeneratedKeys) {
		this.useGeneratedKeys = useGeneratedKeys;
	}

	public String getKeyProperty() {
		return keyProperty;
	}

	public void setKeyProperty(String keyProperty) {
		this.keyProperty = keyProperty;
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

	public ResultMap getResultMap() {
		return resultMap;
	}

	public void setResultMap(ResultMap resultMap) {
		this.resultMap = resultMap;
	}

}