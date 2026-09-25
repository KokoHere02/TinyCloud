package org.batis;

import org.batis.mapping.MappedStatement;

/**
 * @author hch
 * @date 2026/9/25
 */
public interface Executor {

	<T> T query(
		MappedStatement mappedStatement,
		Object parameter
	);

}
