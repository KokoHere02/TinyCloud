package org.batis.session;

/**
 * @author hch
 * @date 2026/9/27
 */
public interface SqlSessionFactory {

	SqlSession openSession();

	SqlSession openSession(boolean autoCommit);

	Configuration getConfiguration();
}
