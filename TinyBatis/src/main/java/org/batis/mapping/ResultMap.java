package org.batis.mapping;

import java.util.List;

public record ResultMap(
	String id,
	Class<?> type,
	List<ResultMapping> mappings
) {

	public ResultMap {
		mappings = List.copyOf(mappings);
	}

}


