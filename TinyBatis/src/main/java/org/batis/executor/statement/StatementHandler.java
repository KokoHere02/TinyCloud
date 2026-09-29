package org.batis.executor.statement;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import org.batis.executor.parameter.ParameterHandler;
import org.batis.mapping.BoundSql;

/**
 * @author hch
 * @date 2026/9/29
 */
public interface StatementHandler {

	PreparedStatement prepare(Connection connection) throws SQLException;

	BoundSql getBoundSql();

	ParameterHandler getParameterHandler();

	void parameterize(PreparedStatement statement) throws SQLException;

	<T> List<T> query(PreparedStatement statement) throws Exception;

	int update(PreparedStatement statement) throws SQLException;
}
