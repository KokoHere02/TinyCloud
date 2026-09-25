package org.batis.binding;

import java.lang.reflect.Proxy;

import org.batis.session.SqlSession;

/**
 * @author hch
 * @date 2026/9/25
 */
public class MapperProxyFactory<T> {

	private final Class<T> mapperInterface;

	public MapperProxyFactory(Class<T> mapperInterface) {
		this.mapperInterface = mapperInterface;
	}

	public Class<T> getMapperInterface() {
		return mapperInterface;
	}

	@SuppressWarnings("unchecked")
	protected T newInstance(MapperProxy<T> mapperProxy) {
		return (T) Proxy.newProxyInstance(mapperInterface.getClassLoader(), new Class[]{mapperInterface}, mapperProxy);
	}

	public T newInstance(SqlSession sqlSession) {
		MapperProxy<T> mapperProxy = new MapperProxy<>(sqlSession, mapperInterface);
		return newInstance(mapperProxy);
	}

}