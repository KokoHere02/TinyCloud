package org.springframework.boot.autoconfigure.condition;

import java.lang.reflect.AnnotatedElement;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.annotation.AnnotationUtils;

/**
 * @author hch
 * @date 2026/10/20
 */
public class OnClassCondition implements Condition {

	@Override
	public boolean matches(ConditionContext context, AnnotatedElement element) {
		ClassLoader loader = context.getClassLoader();
		for (ConditionalOnClass annotation : AnnotationUtils.findAnnotations(element, ConditionalOnClass.class)) {
			for (String name : annotation.name()) {
				try {
					Class.forName(name, false, loader);
				} catch (ClassNotFoundException | LinkageError e) {
					return false;
				}
			}
		}
		return true;
	}

}
