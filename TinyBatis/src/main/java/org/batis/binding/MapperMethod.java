package org.batis.binding;

import java.lang.reflect.Method;
import java.util.List;

import org.batis.mapping.MappedStatement;
import org.batis.mapping.SqlCommandType;
import org.batis.reflection.ParamNameResolver;
import org.batis.session.Configuration;
import org.batis.session.SqlSession;

import static org.batis.mapping.SqlCommandType.*;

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
		if (sqlCommand.getType() == SqlCommandType.SELECT) {
			if (methodSignature.isReturnsMany()) {
				return sqlSession.selectList(sqlCommand.getName(), arg);
			}
			Object result = sqlSession.selectOne(sqlCommand.getName(), arg);
			if (result == null && methodSignature.returnType.isPrimitive()) {
				throw new IllegalArgumentException(
					"Mapper method " + sqlCommand.getName() + " returned null for primitive return type "
						+ methodSignature.returnType.getName());
			}
			return result;
		} else {
			if (sqlCommand.getType() == INSERT || sqlCommand.getType() == DELETE || sqlCommand.getType() == UPDATE) {
				return sqlSession.update(sqlCommand.getName(), arg);
			}
		}
		throw new NullPointerException("Unknown annotation; the unrecognized name is: " + sqlCommand.getType());
	}

	public static class SqlCommand {

		private final String name;
		private final SqlCommandType type;

		public SqlCommand(Class<?> mapperType, Method method, Configuration configuration) {
			this.name = mapperType.getName() + "." + method.getName();
			if (configuration.getMappedStatement(name) == null) {
				throw new IllegalArgumentException("SQL mapping not found:" + name);
			}
			MappedStatement statement = configuration.getMappedStatement(this.name);
			if (statement == null) {
				throw new IllegalArgumentException("SQL mapping not found: " + name);
			}
			this.type = statement.getSqlCommandType();
			if (type == null || type == SqlCommandType.UNKNOWN) {
				throw new IllegalArgumentException("Unknown SQL command type: " + name);
			}
		}
		public String getName() {
			return name;
		}

		public SqlCommandType getType() {
			return type;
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
