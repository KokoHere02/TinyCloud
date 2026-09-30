package org.batis.mapping;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author hch
 * @date 2026/9/26
 */
public class BoundSql {

	private final String sql;
	private final List<ParameterMapping> parameterMappings;
	private final Object parameterObject;
	private final Map<String, Object> additionalParameters;

	public BoundSql(String sql, List<ParameterMapping> parameterMappings, Object parameterObject) {
		this(sql, parameterMappings, parameterObject, Collections.emptyMap());
	}

	public BoundSql(String sql, List<ParameterMapping> parameterMappings, Object parameterObject, Map<String, Object> additionalParameters) {
		this.sql = sql;
		this.parameterMappings = parameterMappings;
		this.parameterObject = parameterObject;
		this.additionalParameters = Collections.unmodifiableMap(new HashMap<>(additionalParameters));
	}

	public Map<String, Object> getAdditionalParameters() {
		return additionalParameters;
	}

	public String getSql() {
		return sql;
	}

	public List<ParameterMapping> getParameterMappings() {
		return parameterMappings;
	}

	public Object getParameterObject() {
		return parameterObject;
	}

}