package org.batis.scripting;

import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.reflect.InvocationTargetException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * @author hch
 * @date 2026/9/29
 */
public final class PropertyAccessor {

	public static Object readProperty(Object parameterObject, String property) {
		if ( parameterObject == null ) return null;

		if ( parameterObject instanceof Map<?,?> map) {
			if (!map.containsKey(property)) {
				throw new IllegalArgumentException(
					"Missing query parameter:" + property
				);
			}
			return map.get(property);
		}

		if (PropertyAccessor.SimpleTypes.isSimpleType(parameterObject.getClass())) {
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
				|| type == String.class || type == BigDecimal.class
				|| type == LocalDate.class || type == LocalDateTime.class
				|| type == double.class || type == Double.class || type == char.class
				|| type == Character.class;
		}

	}
}