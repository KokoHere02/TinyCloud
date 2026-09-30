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

/**
 * @author hch
 * @date 2026/9/26
 */
public class DefaultParameterHandler implements ParameterHandler {


	private final List<Object> values;

	public DefaultParameterHandler(List<Object> values) {
		this.values = Collections.unmodifiableList(new ArrayList<>(values));
	}

	@Override
	public void setParameters(PreparedStatement statement) throws SQLException {
		for (int i = 0; i < values.size(); i++) {
			statement.setObject(i + 1, values.get(i));
		}

	}


}