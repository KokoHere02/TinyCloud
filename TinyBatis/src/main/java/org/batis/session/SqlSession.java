package org.batis.session;

/**
 * @author hch
 * @date 2026/9/25
 */
public interface SqlSession extends Cloneable {

	<T> T selectOne(String statement);

	<T> T selectOne(String statement, Object parameter);

	<T> T getMapper(Class<T> type);

}
