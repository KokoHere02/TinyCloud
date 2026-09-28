package org.batis.builder.annotation;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Collection;
import java.util.List;

import org.batis.annotations.Delete;
import org.batis.annotations.Insert;
import org.batis.annotations.Select;
import org.batis.annotations.Update;
import org.batis.mapping.MappedStatement;
import org.batis.mapping.SqlCommandType;
import org.batis.session.Configuration;

/**
 * @author hch
 * @date 2026/9/27
 */
public class MapperAnnotationBuilder {

	private final Configuration configuration;
	private final Class<?> type;

	public MapperAnnotationBuilder(Configuration configuration, Class<?> type) {
		this.configuration = configuration;
		this.type = type;
	}

	public void parse() {
		for (Method method : type.getMethods()) {
			Select select = method.getAnnotation(Select.class);
			boolean hasSelectAnnotation = select != null;
			if (hasSelectAnnotation) {
				addMappedStatement(method, SqlCommandType.SELECT, select.value());
			}

			Insert insert = method.getAnnotation(Insert.class);
			if (insert != null) {
				checkMultipleAnnotations(hasSelectAnnotation);
				addMappedStatement(method, SqlCommandType.INSERT, insert.value());
			}

			Delete delete = method.getAnnotation(Delete.class);
			if (delete != null) {
				checkMultipleAnnotations(hasSelectAnnotation);
				addMappedStatement(method, SqlCommandType.DELETE, delete.value());
			}

			Update update = method.getAnnotation(Update.class);
			if (update != null) {
				checkMultipleAnnotations(hasSelectAnnotation);
				addMappedStatement(method, SqlCommandType.UPDATE, update.value());
			}
		}
	}

	private void checkMultipleAnnotations(boolean hasSelectAnnotation) {
		if (hasSelectAnnotation) {
			throw new RuntimeException("Multiple annotations are not supported.");
		}
	}

	private void addMappedStatement(Method method, SqlCommandType commandType, String[] sqlFragments) {
		MappedStatement mappedStatement = new MappedStatement();
		mappedStatement.setSqlCommandType(commandType);
		mappedStatement.setSql(String.join(" ", sqlFragments).trim());
		mappedStatement.setId(type.getName() + "." + method.getName());
		mappedStatement.setResultType(resolveResultType(method));
		configuration.addMappedStatement(mappedStatement);
	}

	private Class<?> resolveResultType(Method method) {
		Class<?> returnType = method.getReturnType();
		if (List.class.isAssignableFrom(returnType)) {
			Type genericReturnType = method.getGenericReturnType();
			if (genericReturnType instanceof ParameterizedType parameterizedType) {
				Type elementType = parameterizedType.getActualTypeArguments()[0];
				if (elementType instanceof Class<?> elementClass) {
					return elementClass;
				}
			}
			throw new IllegalArgumentException(
				"Collection element type not supported:" + method.toGenericString()
			);
		}
		if (returnType == void.class
			|| returnType.isArray()
			|| Collection.class.isAssignableFrom(returnType)) {
			throw new IllegalArgumentException(
				"This return type is not supported:" + method.toGenericString()
			);
		}
		return returnType;
	}

}