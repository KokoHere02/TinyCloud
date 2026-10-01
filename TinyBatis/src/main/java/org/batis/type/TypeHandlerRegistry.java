package org.batis.type;

import java.util.HashMap;
import java.util.Map;

/**
 * @author hch
 * @date 2026/10/1
 */
public final class TypeHandlerRegistry {

	private final Map<Class<?>, TypeHandler<?>> handlers = new HashMap<>();

	public TypeHandlerRegistry() {
		register(Integer.class, new IntegerTypeHandler());
		register(int.class, new IntegerTypeHandler());
	}

	public <T> void register(Class<T> javaType, TypeHandler<T> typeHandler ) {
		handlers.put(javaType, typeHandler);
	}

	@SuppressWarnings("unchecked")
	public <T> TypeHandler<T> getTypeHandle(Class<T> javaType) {
		TypeHandler<?> handler = handlers.get(javaType);
		if (handler == null) {
			throw new IllegalArgumentException(
				"No TypeHandler for " + javaType.getName()
			);
		}
		return (TypeHandler<T>) handler;
	}
}