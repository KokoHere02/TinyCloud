package org.batis.executor.parameter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.batis.mapping.BoundSql;
import org.batis.mapping.ParameterMapping;
import org.batis.scripting.PropertyAccessor;

/**
 * @author hch
 * @date 2026/9/30
 */
public final class ParameterValueResolver {
	private ParameterValueResolver() {
	}

	public static List<Object> resolve(BoundSql boundSql) {
		List<Object> values = new ArrayList<>();
		Map<String, Object> additional =
			boundSql.getAdditionalParameters();

		for (ParameterMapping mapping : boundSql.getParameterMappings()) {
			String property = mapping.getProperty();

			Object value;
			if (additional.containsKey(property)) {
				value = additional.get(property);
			} else {
				value = PropertyAccessor.readProperty(
					boundSql.getParameterObject(), property);
			}

			values.add(value);
		}

		return values;
	}
}