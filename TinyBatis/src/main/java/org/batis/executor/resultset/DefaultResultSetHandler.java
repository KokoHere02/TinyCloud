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

/**
 * @author hch
 * @date 2026/9/29
 */
public class DefaultResultSetHandler implements ResultSetHandler {

	@Override
	public <T> List<T> handleResultSets(ResultSet resultSet, MappedStatement mappedStatement) throws Exception {
		List<T> queryResult = new ArrayList<>();
		ResultMap resultMap = mappedStatement.getResultMap();
		while (resultSet.next()) {
			if (resultMap != null) {
				mapRowWithResultMap(resultSet, resultMap);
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
			Class<?> typeClass = boxedType(field.getType());
			Object value = resultSet.getObject(mapping.column(), typeClass);
			field.setAccessible(true);
			field.set(bean, value);
		}
		return bean;
	}

	private Class<?> boxedType(Class<?> fieldType) {
		if (fieldType == null) {
			throw new IllegalArgumentException(
				"fieldType cannot be empty");
		}
		if (fieldType == long.class ) {
			return Long.class;
		} else if (fieldType == int.class) {
			return Integer.class;
		} else if (fieldType == boolean.class) {
			return Boolean.class;
		} else {
			return fieldType;
		}

	}

	private Object mapRow(ResultSet resultSet, Class<?> resultType)
		throws Exception {
		if (PropertyAccessor.SimpleTypes.isSimpleType(resultType)) {
			Class<?> targetType = resultType;
			if (resultType == long.class) {
				targetType = Long.class;
			} else if (resultType == int.class) {
				targetType = Integer.class;
			} else if (resultType == boolean.class) {
				targetType = Boolean.class;
			}
			Object value = resultSet.getObject(1, targetType);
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
			Object value = resultSet.getObject(i);
			Field field = resultType.getDeclaredField(columnLabel);
			field.setAccessible(true);
			field.set(result, value);
		}
		return result;
	}

}