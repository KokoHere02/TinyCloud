package org.batis.executor;

import java.sql.SQLException;
import java.util.List;

import org.batis.mapping.MappedStatement;

/**
 * @author hch
 * @date 2026/9/25
 */
public interface Executor {

	<T> List<T> query(
		MappedStatement mappedStatement,
		Object parameter
	);

	void close(boolean forceRollback);

	void commit(boolean required) throws SQLException;

	void rollback(boolean required) throws SQLException;

	boolean isClosed();

	int update(
		MappedStatement mappedStatement,
		Object parameter
	);

	void clearLocalCache();

}
