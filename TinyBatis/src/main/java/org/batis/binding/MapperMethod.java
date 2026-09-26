package org.batis.binding;

import java.lang.reflect.Method;
import java.util.List;

import org.batis.reflection.ParamNameResolver;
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
		if (methodSignature.isReturnsMany()) {
			return sqlSession.selectList(sqlCommand.getName(), arg);
		}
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

		private final boolean returnsMany;
		private final Class<?> returnType;
		private final ParamNameResolver paramNameResolver;

		public MethodSignature(Method method) {
			this.paramNameResolver = new ParamNameResolver(method);
			returnType =  method.getReturnType();
			returnsMany = List.class.isAssignableFrom(returnType);
		}

		public boolean isReturnsMany() {
			return returnsMany;
		}

		public Object convertArgsToSqlCommandParam(Object[] args) {
			return paramNameResolver.getNamedParams(args);
		}

	}

}