package org.batis.binding;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;

import org.batis.session.SqlSession;

/**
 * @author hch
 * @date 2026/9/25
 */
public class MapperProxy<T> implements InvocationHandler {

	private final SqlSession sqlSession;
	private final Class<T> mapperType;

	public MapperProxy(SqlSession sqlSession, Class<T> mapperType) {
		this.sqlSession = sqlSession;
		this.mapperType = mapperType;
	}

	@Override
	public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {

		if (method.getDeclaringClass() == Object.class) {
			return switch (method.getName()) {
				case "toString" -> "MapperProxy(" + mapperType.getName() + ")";
				case "equals" -> proxy == args[0];
				case "hashCode" -> System.identityHashCode(proxy);
				default -> throw new UnsupportedOperationException(method.getName());
			};
		}
		// 占时只支持一个查询参数
		if (method.getParameterCount() > 1) {
			throw new UnsupportedOperationException("占时只支持一个参数查询");
		}

		String statemenId = mapperType.getName() + "." + method.getName();
		Object parameter =
			args == null || args.length == 0 ? null : args[0];

		return sqlSession.selectOne(statemenId, parameter);
	}

}
