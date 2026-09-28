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
			Object value = readProperty(parameterObject, property);
			statement.setObject(i + 1, value);
		}
	}

	private Object readProperty(Object parameterObject, String property) {
		if ( parameterObject == null ) return null;

		if ( parameterObject instanceof Map<?,?> map) {
			if (!map.containsKey(property)) {
				throw new IllegalArgumentException(
					"Missing query parameter:" + property
				);
			}
			return map.get(property);
		}

		if (SimpleTypes.isSimpleType(parameterObject.getClass())) {
			return parameterObject;
		}

		try {
			for (PropertyDescriptor descriptor :
				Introspector.getBeanInfo(parameterObject.getClass()).getPropertyDescriptors()) {
				if (descriptor.getName().equals(property) && descriptor.getReadMethod() != null) {
					return descriptor.getReadMethod().invoke(parameterObject);
				}
			}

		} catch (InvocationTargetException | IllegalAccessException | IntrospectionException e) {
			throw new IllegalArgumentException(
				"读取查询参数失败：" + property, e
			);
		}
		throw new IllegalArgumentException(
			"找不到可读属性：" + property
		);
	}

	public final class SimpleTypes {
		private SimpleTypes() {
		}
		public static boolean isSimpleType(Class<?> type) {
			return type == long.class || type == Long.class
				|| type == int.class || type == Integer.class
				|| type == boolean.class || type == Boolean.class
				|| type == String.class;
		}

	}

}