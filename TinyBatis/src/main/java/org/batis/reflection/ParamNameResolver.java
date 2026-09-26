package org.batis.reflection;

import java.lang.annotation.Annotation;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

import org.batis.annotations.Param;
import org.batis.session.Configuration;

/**
 * @author hch
 * @date 2026/9/26
 */
public class ParamNameResolver {

	private final SortedMap<Integer, String> names;
	// todo 暂时留着默认为true
	private final boolean useActualParamName = true;

	private boolean hasParamAnnotation;

	public ParamNameResolver(Method method) {
		final SortedMap<Integer, String> map = new TreeMap<>();
		final Annotation[][] paramAnnotations = method.getParameterAnnotations();
		int paramCount = paramAnnotations.length;

		for (int paramIndex = 0; paramIndex < paramCount; paramIndex++) {
			String name = null;
			for (Annotation annotation : paramAnnotations[paramIndex]) {
				if (annotation instanceof Param) {
					hasParamAnnotation = true;
					name = ((Param) annotation).value();
					break;
				}
			}
			if (name == null) {
				if (useActualParamName) {
					name = getActualParamName(method, paramIndex);
				}
				if (name == null) {
					name = "param" + map.size();
				}
			}
			if (map.containsValue(name)){
				throw new IllegalArgumentException(
					"Duplicate parameter name:" + name + "，method：" + method.getName()
				);
			}
			map.put(paramIndex, name);
		}
		names = Collections.unmodifiableSortedMap(map);

	}

	private String getActualParamName(Executable executable, int paramIndex) {
		Parameter parameter = executable.getParameters()[paramIndex];
		return parameter.isNamePresent() ? parameter.getName() : null;
	}

	public Object getNamedParams(Object[] args) {
		if (args == null || names.isEmpty()) {
			return null;
		}
		if (!hasParamAnnotation && names.size() == 1) {
			return args[names.firstKey()];
		}
		HashMap<String, Object> paramsMap = new HashMap<>();
		for (Map.Entry<Integer, String> entry : names.entrySet()) {
			paramsMap.put(entry.getValue(), args[entry.getKey()]);
		}
		return paramsMap;
	}

}