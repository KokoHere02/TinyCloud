package org.batis.binding;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.batis.builder.annotation.MapperAnnotationBuilder;
import org.batis.exception.PersistenceException;
import org.batis.session.Configuration;
import org.batis.session.SqlSession;

/**
 * @author hch
 * @date 2026/9/25
 */
public class MapperRegistry {

	private final Configuration config;
	private final Map<Class<?>, MapperProxyFactory<?>> knownMappers = new ConcurrentHashMap<>();

	public MapperRegistry(Configuration config) {
		this.config = config;
	}

	public <T> T getMapper(Class<?> type, SqlSession sqlSession) {
		MapperProxyFactory<T> proxyFactory = (MapperProxyFactory<T>) knownMappers.get(type);
		if (proxyFactory == null) {
			throw new PersistenceException("Type " + type + " is not known to the MapperRegistry.");
		}
		try {
			return proxyFactory.newInstance(sqlSession);
		} catch (Exception e) {
			throw new PersistenceException("Could not create Mapper proxy for " + type.getName(), e);
		}
	}

	public <T> boolean hasMapper(Class<T> type) {
		return knownMappers.containsKey(type);
	}

	public <T> void addMapper(Class<T> type) {
		if (type.isInterface()) {
			if (hasMapper(type)) {
				throw new PersistenceException("Type " + type + " is already known to the MapperRegistry.");
			}

			boolean loadCompleted = false;
			try {
				knownMappers.put(type, new MapperProxyFactory<>(type));
				new MapperAnnotationBuilder(config, type).parse();
				loadCompleted = true;
			} finally {
				if (!loadCompleted) {
					knownMappers.remove(type);
				}
			}
		}
	}
}
