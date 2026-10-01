package org.batis.scripting.defaults;

import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.reflect.InvocationTargetException;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.batis.executor.parameter.ParameterHandler;
import org.batis.mapping.BoundSql;
import org.batis.mapping.ParameterMapping;
import org.batis.scripting.PropertyAccessor;
import org.batis.type.TypeHandler;
import org.batis.type.TypeHandlerRegistry;

/**
 * @author hch
 * @date 2026/9/26
 */
public class DefaultParameterHandler implements ParameterHandler {

	private final List<Object> values;
	private final TypeHandlerRegistry typeHandlerRegistry;

	public DefaultParameterHandler(List<Object> values, TypeHandlerRegistry typeHandlerRegistry) {
		this.values = values;
		this.typeHandlerRegistry = typeHandlerRegistry;
	}

	@Override
	public void setParameters(PreparedStatement statement) throws SQLException {
		for (int i = 0; i < values.size(); i++) {
			Object value = values.get(i);
			if (value != null) {
				bind(statement, i + 1, value.getClass(), value);
			} else {
				statement.setObject(i + 1, null);
			}
		}
	}

	private <T> void bind(
		PreparedStatement ps,
		int index,
		Class<T> javaType,
		Object value
	) throws SQLException {
		TypeHandler<T> handle = typeHandlerRegistry.getTypeHandle(javaType);
		handle.setParameter(ps, index, javaType.cast(value), null);
	}


}