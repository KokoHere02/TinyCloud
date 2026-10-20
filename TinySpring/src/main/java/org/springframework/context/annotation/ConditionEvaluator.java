package org.springframework.context.annotation;

import java.lang.reflect.AnnotatedElement;
import java.util.LinkedHashSet;
import java.util.Set;

import org.springframework.core.annotation.AnnotationUtils;

/**
 * @author hch
 * @date 2026/10/20
 */
public class ConditionEvaluator {

	private final ConditionContext context;

	public ConditionEvaluator(ConditionContext context) {
		this.context = context;
	}

	public boolean shouldSkip(AnnotatedElement element) {
		Set<Class<? extends Condition>> conditionTypes = new LinkedHashSet<>();
		for (Conditional conditional : AnnotationUtils.findAnnotations(element, Conditional.class)) {
			java.util.Collections.addAll(conditionTypes, conditional.value());
		}
		for (Class<? extends Condition> conditionType : conditionTypes) {
			Condition condition = createCondition(conditionType);
			if (!condition.matches(context, element)) {
				return true;
			}
		}
		return false;
	}

	private Condition createCondition(
		Class<? extends Condition> type) {
		try {
			return type.getDeclaredConstructor().newInstance();
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(
				"Failed to create condition: " + type.getName(), e);
		}
	}
}
