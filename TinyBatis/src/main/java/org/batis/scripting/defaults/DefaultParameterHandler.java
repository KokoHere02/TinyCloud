package org.batis.scripting.defaults;

import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.reflect.InvocationTargetException;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import org.batis.executor.parameter.ParameterHandler;
import org.batis.mapping.BoundSql;
import org.batis.mapping.ParameterMapping;
import org.batis.scripting.PropertyAccessor;

/**
 * @author hch
 * @date 2026/9/26
 */
public class DefaultParameterHandler implements ParameterHandler {

	private final BoundSql boundSql;

	public DefaultParameterHandler(BoundSql boundSql) {
		this.boundSql = boundSql;
	}

	@Override
	public void setParameters(PreparedStatement statement) throws SQLException {

		List<ParameterMapping> mappings = boundSql.getParameterMappings();
		Object parameterObject = boundSql.getParameterObject();

		for (int i = 0; i < mappings.size(); i++) {
			String property = mappings.get(i).getProperty();
			Object value = PropertyAccessor.readProperty(parameterObject, property);
			statement.setObject(i + 1, value);
		}
	}


}