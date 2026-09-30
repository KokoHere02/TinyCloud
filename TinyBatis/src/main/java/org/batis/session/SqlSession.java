package org.batis.session;

import java.util.List;

/**
 * @author hch
 * @date 2026/9/25
 */
public interface SqlSession extends AutoCloseable {

	<T> T selectOne(String statement);

	<T> T selectOne(String statement, Object parameter);

	<T> List<T> selectList(String statement, Object parameter);

	<T> T getMapper(Class<T> type);

	Configuration getConfiguration();

	void commit();

	void commit(boolean force);

	void rollback();

	void rollback(boolean force);

	void close();

	int insert(String statement, Object parameter);

	int update(String statement, Object parameter);

	int delete(String statement);

	int delete(String statement, Object parameter);

	void clearLocalCache();

}
