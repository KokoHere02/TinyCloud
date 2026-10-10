package org.springframework.batis.spring;

import org.batis.session.ExecutorType;
import org.batis.session.SqlSession;

import org.springframework.transaction.support.ResourceHolderSupport;

/**
 * @author hch
 * @date 2026/10/10
 */
public final class SqlSessionHolder extends ResourceHolderSupport {

	private final SqlSession sqlSession;

	private final ExecutorType executorType;

	public SqlSessionHolder(SqlSession sqlSession, ExecutorType executorType) {
		this.sqlSession = sqlSession;
		this.executorType = executorType;
	}

	public SqlSession getSqlSession() {
		return sqlSession;
	}

	public ExecutorType getExecutorType() {
		return executorType;
	}

}