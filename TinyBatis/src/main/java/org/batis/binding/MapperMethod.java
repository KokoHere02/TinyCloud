package org.batis.binding;

import java.lang.reflect.Method;
import java.util.Collection;

import org.batis.session.Configuration;
import org.batis.session.SqlSession;

/**
 * @author hch
 * @date 2026/9/26
 */
public class MapperMethod {

	private final SqlCommand sqlCommand;
	private final MethodSignature methodSignature;

	public MapperMethod(Class<?> mapperType, Method method, Configuration configuration) {
		this.sqlCommand = new SqlCommand(mapperType, method, configuration);
		this.methodSignature = new MethodSignature(method);
	}

	public Object execute(SqlSession sqlSession,Object[] args) {
		Object arg = methodSignature.convertArgsToSqlCommandParam(args);

		return sqlSession.selectOne(sqlCommand.getName(), arg);
	}

	public static class SqlCommand {

		private final String name;

		public SqlCommand(Class<?> mapperType, Method method, Configuration configuration) {
			this.name = mapperType.getName() + "." + method.getName();
			if (configuration.getMappedStatement(name) == null) {
				throw new IllegalArgumentException("SQL mapping not found:" + name);
			}
		}
		public String getName() {
			return name;
		}
	}

	public static class MethodSignature {

		public MethodSignature(Method method) {
			if (method.getParameterCount() > 1) {
				throw new UnsupportedOperationException("Currently supports only zero or one parameter.");
			}

			Class<?> returnType = method.getReturnType();
			if (returnType == void.class || returnType.isArray() || Collection.class.isAssignableFrom(returnType)) {
				throw new UnsupportedOperationException("Currently, only returning a single object is supported.");
			}
		}

		public Object convertArgsToSqlCommandParam(Object[] args) {
			return args == null || args.length == 0 ? null : args[0];
		}

	}

}