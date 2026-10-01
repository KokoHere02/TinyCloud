package org.batis.executor.statement;

import java.lang.reflect.Field;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import org.batis.executor.parameter.ParameterHandler;
import org.batis.executor.resultset.DefaultResultSetHandler;
import org.batis.executor.resultset.ResultSetHandler;
import org.batis.mapping.BoundSql;
import org.batis.mapping.MappedStatement;
import org.batis.mapping.SqlCommandType;
import org.batis.scripting.defaults.DefaultParameterHandler;
import org.batis.type.TypeHandler;
import org.batis.type.TypeHandlerRegistry;

/**
 * @author hch
 * @date 2026/9/29
 */
public class PreparedStatementHandler implements StatementHandler {

	protected final BoundSql boundSql;
	protected final ParameterHandler parameterHandler;
	protected final MappedStatement mappedStatement;
	protected final ResultSetHandler resultSetHandler;
	private final TypeHandlerRegistry registry;
	private final Object parameterObject;

	public PreparedStatementHandler(MappedStatement mappedStatement, BoundSql boundSql, List<Object> values, TypeHandlerRegistry registry, Object parameterObject) {
		this.boundSql = boundSql;
		this.parameterHandler = new DefaultParameterHandler(values, registry);
		this.mappedStatement = mappedStatement;
		this.resultSetHandler = new DefaultResultSetHandler(registry);
		this.registry = registry;
		this.parameterObject = parameterObject;
	}

	@Override
	public BoundSql getBoundSql() {
		return boundSql;
	}

	@Override
	public ParameterHandler getParameterHandler() {
		return parameterHandler;
	}

	@Override
	public void parameterize(PreparedStatement statement) throws SQLException {
		parameterHandler.setParameters(statement);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T> List<T> query(PreparedStatement statement) throws Exception {
		try (ResultSet resultSet = statement.executeQuery()) {
			return resultSetHandler.handleResultSets(
				resultSet,
				mappedStatement
			);
		}
	}

	@Override
	public int update(PreparedStatement statement) throws Exception {
		Field keyField = null;
		TypeHandler<?> keyHandler = null;
		if (needsGeneratedKeys()) {
			String property = mappedStatement.getKeyProperty();
			if (parameterObject == null) {
				throw new IllegalArgumentException(
					"Generated key requires a parameter object"
				);
			}
			if (property == null || property.isBlank()) {
				throw new IllegalArgumentException(
					"Missing keyProperty: " + mappedStatement.getId()
				);
			}
			keyField = parameterObject.getClass().getDeclaredField(property);
			keyField.setAccessible(true);
			keyHandler = registry.getTypeHandle(keyField.getType());
		}
		int rows = statement.executeUpdate();
		if (keyField != null && rows > 0) {
			try (ResultSet keys = statement.getGeneratedKeys()) {
				if (!keys.next()) {
					throw new SQLException(
						"No generated key returned: " + mappedStatement.getId()
					);
				}
				Object id = keyHandler.getResult(keys, 1);
				if (id == null) {
					throw new SQLException("Generated key is NULL");
				}
				keyField.set(parameterObject, id);
			}
		}

		return rows;
	}

	@Override
	public PreparedStatement prepare(Connection connection) throws SQLException {
		if (needsGeneratedKeys()) {
			return connection.prepareStatement(
				boundSql.getSql(),
				Statement.RETURN_GENERATED_KEYS
			);
		}
		return connection.prepareStatement(boundSql.getSql());
	}

	private boolean needsGeneratedKeys() {
		return mappedStatement.getSqlCommandType() == SqlCommandType.INSERT
			&& Boolean.TRUE.equals(mappedStatement.getUseGeneratedKeys());
	}

}