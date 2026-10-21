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
		return shouldSkip(element, null);
	}

	/** A null phase preserves the standalone API: evaluate every condition. */
	public boolean shouldSkip(AnnotatedElement element, ConditionPhase phase) {
		for (Class<? extends Condition> conditionType : getConditionTypes(element)) {
			Condition condition = createCondition(conditionType);
			if ((phase == null || condition.getPhase() == phase) && !condition.matches(context, element)) {
				return true;
			}
		}
		return false;
	}

	/** Detect late conditions without evaluating them against an incomplete registry. */
	public boolean hasConditions(AnnotatedElement element, ConditionPhase phase) {
		for (Class<? extends Condition> conditionType : getConditionTypes(element)) {
			if (createCondition(conditionType).getPhase() == phase) {
				return true;
			}
		}
		return false;
	}

	private Set<Class<? extends Condition>> getConditionTypes(AnnotatedElement element) {
		Set<Class<? extends Condition>> conditionTypes = new LinkedHashSet<>();
		for (Conditional conditional : AnnotationUtils.findAnnotations(element, Conditional.class)) {
			java.util.Collections.addAll(conditionTypes, conditional.value());
		}
		return conditionTypes;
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
