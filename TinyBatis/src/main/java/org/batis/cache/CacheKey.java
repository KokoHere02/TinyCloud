package org.batis.cache;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record CacheKey(
	String statementId,
	String sql,
	List<Object> parameterValues
) {
	public CacheKey {
		parameterValues = Collections.unmodifiableList(
			new ArrayList<>(parameterValues));
	}
}
