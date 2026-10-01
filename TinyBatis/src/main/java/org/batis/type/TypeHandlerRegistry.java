package org.batis.type;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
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

		register(BigDecimal.class, new BigDecimalTypeHandler());

		register(Boolean.class, new BooleanTypeHandler());
		register(boolean.class, new BooleanTypeHandler());

		register(char.class, new CharacterTypeHandler());
		register(Character.class, new CharacterTypeHandler());

		register(double.class, new DoubleTypeHandler());
		register(Double.class, new DoubleTypeHandler());

		register(LocalDate.class, new LocalDateTypeHandler());
		register(LocalDateTime.class, new LocalDateTimeTypeHandler());

		register(long.class, new LongTypeHandler());
		register(Long.class, new LongTypeHandler());

		register(String.class, new StringTypeHandler());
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