package org.batis.executor.resultset;

import java.lang.reflect.Field;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.List;

import org.batis.mapping.MappedStatement;
import org.batis.mapping.ResultMap;
import org.batis.mapping.ResultMapping;
import org.batis.scripting.PropertyAccessor;
import org.batis.type.TypeHandler;
import org.batis.type.TypeHandlerRegistry;

/**
 * @author hch
 * @date 2026/9/29
 */
public class DefaultResultSetHandler implements ResultSetHandler {

	private final TypeHandlerRegistry registry;

	public DefaultResultSetHandler(TypeHandlerRegistry registry) {
		this.registry = registry;
	}

	@Override
	public <T> List<T> handleResultSets(ResultSet resultSet, MappedStatement mappedStatement) throws Exception {
		List<T> queryResult = new ArrayList<>();
		ResultMap resultMap = mappedStatement.getResultMap();
		while (resultSet.next()) {
			if (resultMap != null) {
				queryResult.add((T)mapRowWithResultMap(resultSet, resultMap));
			} else {
				queryResult.add((T) mapRow(resultSet, mappedStatement.getResultType()));
			}
		}
		return queryResult;
	}

	private Object mapRowWithResultMap(
		ResultSet resultSet,
		ResultMap resultMap
	) throws Exception {
		Object bean = resultMap.type().getDeclaredConstructor().newInstance();

		for (ResultMapping mapping : resultMap.mappings()) {
			Field field = resultMap.type().getDeclaredField(mapping.property());
			TypeHandler<?> typeHandle = registry.getTypeHandle(field.getType());
			Object value = typeHandle.getResult(resultSet, mapping.column());
			if (value == null && field.getType().isPrimitive()) {
				throw new IllegalArgumentException(
					"SQL NULL cannot be mapped to field " + field.getName()
						+ " of type " + field.getType().getName()
				);
			}
			field.setAccessible(true);
			field.set(bean, value);
		}
		return bean;
	}

	private Object mapRow(ResultSet resultSet, Class<?> resultType)
		throws Exception {
		if (PropertyAccessor.SimpleTypes.isSimpleType(resultType)) {
			TypeHandler<?> typeHandle = registry.getTypeHandle(resultType);
			Object value = typeHandle.getResult(resultSet, 1);
			if (value == null && resultType.isPrimitive()) {
				throw new IllegalArgumentException(
					"SQL NULL cannot be mapped to " + resultType.getName());
			}
			return value;
		}
		Object result = resultType.getDeclaredConstructor().newInstance();
		ResultSetMetaData metaData = resultSet.getMetaData();
		int columnCount = metaData.getColumnCount();
		for (int i = 1; i <= columnCount; i++) {
			String columnLabel = metaData.getColumnLabel(i);
			Field field = resultType.getDeclaredField(columnLabel);

			TypeHandler<?> handler = registry.getTypeHandle(field.getType());
			Object value = handler.getResult(resultSet, i);
			if (value == null && field.getType().isPrimitive()) {
				throw new IllegalArgumentException(
					"SQL NULL cannot be mapped to field " + field.getName()
						+ " of type " + field.getType().getName()
				);
			}
			field.setAccessible(true);
			field.set(result, value);
		}
		return result;
	}

}