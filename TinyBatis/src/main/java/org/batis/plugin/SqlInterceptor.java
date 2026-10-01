package org.batis.plugin;

import java.util.List;

import org.batis.executor.parameter.ParameterValueResolver;
import org.batis.mapping.BoundSql;
import org.batis.mapping.MappedStatement;

/**
 * @author hch
 * @date 2026/10/1
 */
public class SqlInterceptor implements Interceptor {

	@Override
	public Object intercept(Invocation invocation) throws Throwable {
		MappedStatement statement =
			(MappedStatement) invocation.args()[0];
		Object parameter = invocation.args()[1];

		BoundSql boundSql =
			statement.getSqlSource().getBoundSql(parameter);

		List<Object> values = ParameterValueResolver.resolve(boundSql);

		String prefix = "[" + statement.getId() + "] ";

		System.out.println(prefix + "SQL: " + boundSql.getSql());
		System.out.println(prefix + "Parameters: " + values);

		long start = System.nanoTime();

		try {
			Object result = invocation.proceed();

			if (result instanceof List<?> rows) {
				System.out.println(prefix + "Result rows: " + rows.size());
			} else if (result instanceof Integer affectedRows) {
				System.out.println(prefix + "Affected rows: " + affectedRows);
			}

			return result;
		} catch (Throwable e) {
			System.err.println(prefix + "Failed: " + e.getMessage());
			throw e; // 打印后继续抛出，不能吞掉异常
		} finally {
			double elapsedMs =
				(System.nanoTime() - start) / 1_000_000.0;
			System.out.println(prefix + "Time: " + elapsedMs + " ms");
		}
	}

}