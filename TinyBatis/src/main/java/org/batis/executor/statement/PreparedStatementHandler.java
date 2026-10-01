package org.batis.executor.statement;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import org.batis.executor.parameter.ParameterHandler;
import org.batis.executor.resultset.DefaultResultSetHandler;
import org.batis.executor.resultset.ResultSetHandler;
import org.batis.mapping.BoundSql;
import org.batis.mapping.MappedStatement;
import org.batis.scripting.defaults.DefaultParameterHandler;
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

	public PreparedStatementHandler(MappedStatement mappedStatement, BoundSql boundSql, List<Object> values, TypeHandlerRegistry registry) {
		this.boundSql = boundSql;
		this.parameterHandler = new DefaultParameterHandler(values, registry);
		this.mappedStatement = mappedStatement;
		this.resultSetHandler = new DefaultResultSetHandler(registry);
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
	public int update(PreparedStatement statement) throws SQLException {
		return statement.executeUpdate();
	}

	@Override
	public PreparedStatement prepare(Connection connection) throws SQLException {
		return connection.prepareStatement(boundSql.getSql());
	}

}