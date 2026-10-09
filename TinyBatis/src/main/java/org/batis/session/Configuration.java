package org.batis.session;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.sql.DataSource;

import org.batis.binding.MapperRegistry;
import org.batis.executor.Executor;
import org.batis.executor.SimpleExecutor;
import org.batis.mapping.MappedStatement;
import org.batis.mapping.ResultMap;
import org.batis.plugin.Interceptor;
import org.batis.plugin.InterceptorChain;
import org.batis.transaction.Transaction;
import org.batis.transaction.TransactionFactory;
import org.batis.transaction.jdbc.JdbcTransactionFactory;
import org.batis.type.TypeHandlerRegistry;

/**
 * @author hch
 * @date 2026/9/25
 */
public class Configuration {

	private DataSource dataSource;
	protected final MapperRegistry mapperRegistry = new MapperRegistry(this);
	private final Map<String, ResultMap> resultMaps = new HashMap<>();
	private final TypeHandlerRegistry typeHandlerRegistry = new TypeHandlerRegistry();
	private final InterceptorChain interceptorChain = new InterceptorChain();
	private TransactionFactory transactionFactory = new JdbcTransactionFactory();

	private final Map<String, MappedStatement> mappedStatements
		= new HashMap<>();

	public DataSource getDataSource() {
		return dataSource;
	}

	public void setDataSource(DataSource dataSource) {
		this.dataSource = dataSource;
	}

	public TypeHandlerRegistry getTypeHandlerRegistry() {
		return typeHandlerRegistry;
	}

	public void addMappedStatement(MappedStatement mappedStatement) {
		String id = mappedStatement.getId();

		if (mappedStatements.containsKey(id)) {
			throw new IllegalArgumentException(
				"Duplicate mapped statement ID: " + id);
		}
		mappedStatements.put(id, mappedStatement);
	}

	public TransactionFactory getTransactionFactory() {
		return transactionFactory;
	}

	public void setTransactionFactory(TransactionFactory transactionFactory) {
		this.transactionFactory = Objects.requireNonNull(
			transactionFactory, "transactionFactory must not be null");
	}

	public void addResultMap(ResultMap resultMap) {
		if (resultMaps.putIfAbsent(resultMap.id(), resultMap) != null) {
			throw new IllegalArgumentException(
				"Duplicate resultMap: " + resultMap.id());
		}
	}
	public ResultMap getResultMap(String id) {
		ResultMap resultMap = resultMaps.get(id);
		if (resultMap == null) {
			throw new IllegalArgumentException("ResultMap not found: " + id);
		}
		return resultMap;
	}

	public void addInterceptor(Interceptor interceptor) {
		interceptorChain.addInterceptor(interceptor);
	}

	public Executor newExecutor(Transaction transaction) {
		Executor executor = new SimpleExecutor(this, transaction);
		return interceptorChain.pluginAll(executor);
	}

	public boolean hasMapper(Class<?> type) {
		return mapperRegistry.hasMapper(type);
	}

	public <T> T getMapper(Class<T> type, SqlSession sqlSession) {
		return mapperRegistry.getMapper(type, sqlSession);
	}

	public <T> void addMapper(Class<T> type) {
		mapperRegistry.addMapper(type);
	}

	public MappedStatement getMappedStatement(String id) {
		return mappedStatements.get(id);
	}

}
