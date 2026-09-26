package org.batis.executor;

import java.lang.reflect.Field;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.batis.Executor;
import org.batis.executor.parameter.ParameterHandler;
import org.batis.mapping.BoundSql;
import org.batis.mapping.MappedStatement;
import org.batis.mapping.SqlParser;
import org.batis.scripting.defaults.DefaultParameterHandler;
import org.batis.session.Configuration;

/**
 * @author hch
 * @date 2026/9/25
 */
public class SimpleExecutor implements Executor {

	private final Configuration configuration;

	public SimpleExecutor(Configuration configuration) {
		this.configuration = configuration;
	}

	@Override
	public <T> List<T> query(MappedStatement mappedStatement, Object parameter) {
		String sql = mappedStatement.getSql();
		Class<?> resultType = mappedStatement.getResultType();
		DataSource dataSource = configuration.getDataSource();
		BoundSql boundSql = SqlParser.parse(sql, parameter);

		try (
			Connection cone = dataSource.getConnection();
			PreparedStatement preparedStatement = cone.prepareStatement(boundSql.getSql());
			) {

			ParameterHandler parameterHandler = new DefaultParameterHandler(boundSql);
			parameterHandler.setParameters(preparedStatement);

			try ( ResultSet resultSet = preparedStatement.executeQuery() ) {
				List<T> queryResult = new ArrayList<>();
				while (resultSet.next()) {
					Object result = resultType.getDeclaredConstructor().newInstance();
					ResultSetMetaData metaData = resultSet.getMetaData();
					int columnCount = metaData.getColumnCount();
					for (int i = 1; i <= columnCount; i++) {
						String columnLabel = metaData.getColumnLabel(i);
						Object value = resultSet.getObject(i);
						Field field = resultType.getDeclaredField(columnLabel);
						field.setAccessible(true);
						field.set(result, value);
					}
					queryResult.add((T) result);
				}

				return queryResult;
			}

		} catch (Exception  e) {
			throw new RuntimeException("Failed to execute query or map results.", e);
		}
	}

}