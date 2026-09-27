package org.batis.session.defaults;


import org.batis.executor.SimpleExecutor;
import org.batis.session.Configuration;
import org.batis.session.SqlSession;
import org.batis.session.SqlSessionFactory;
import org.batis.transaction.Transaction;
import org.batis.transaction.jdbc.JdbcTransaction;

/**
 * @author hch
 * @date 2026/9/27
 */
public class DefaultSqlSessionFactory implements SqlSessionFactory {

	private final Configuration configuration;

	public DefaultSqlSessionFactory(Configuration configuration) {
		this.configuration = configuration;
	}

	@Override
	public SqlSession openSession() {
		Transaction transaction =
			new JdbcTransaction(configuration.getDataSource());
		return new DefaultSqlSession(configuration,new SimpleExecutor(configuration, transaction));
	}

	@Override
	public SqlSession openSession(boolean autoCommit) {
		Transaction transaction =
			new JdbcTransaction(configuration.getDataSource(), autoCommit);
		return new DefaultSqlSession(configuration,new SimpleExecutor(configuration, transaction), autoCommit);
	}

}