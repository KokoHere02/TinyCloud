package org.springframework.boot.autoconfigure.condition;


import java.lang.reflect.AnnotatedElement;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.env.Environment;

/**
 * @author hch
 * @date 2026/10/20
 */
public class OnPropertyCondition implements Condition {

	@Override
	public boolean matches(ConditionContext context, AnnotatedElement element) {
		for (ConditionalOnProperty annotation : AnnotationUtils.findAnnotations(element, ConditionalOnProperty.class)) {
			if (!matches(context.getEnvironment(), annotation)) {
				return false;
			}
		}
		return true;
	}

	private boolean matches(Environment env, ConditionalOnProperty annotation) {
		String prefix = annotation.prefix().trim();
		if (!prefix.isEmpty() && !prefix.endsWith(".")) {
			prefix += ".";
		}
		for (String name : annotation.name()) {
			String key = prefix + name;
			String value = env.getProperty(key);
			if (value == null) {
				if (!annotation.matchIfMissing()) {
					return false;
				}
				continue;
			}
			String expected = annotation.havingValue();
			if (expected.isEmpty()) {
				// 默认：存在且不为 false
				if ("false".equalsIgnoreCase(value)) {
					return false;
				}
			} else if (!expected.equalsIgnoreCase(value)) {
				return false;
			}
		}
		return true;
	}

}
