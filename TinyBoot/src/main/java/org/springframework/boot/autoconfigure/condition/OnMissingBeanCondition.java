package org.springframework.boot.autoconfigure.condition;

import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Method;

import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.ConditionPhase;
import org.springframework.core.annotation.AnnotationUtils;

/**
 * @author hch
 * @date 2026/10/20
 */
public class OnMissingBeanCondition implements Condition {

	@Override
	public ConditionPhase getPhase() {
		return ConditionPhase.REGISTER_BEAN;
	}

	@Override
	public boolean matches(ConditionContext context, AnnotatedElement element) {
		BeanDefinitionRegistry registry = context.getRegistry();
		for (ConditionalOnMissingBean annotation : AnnotationUtils.findAnnotations(element, ConditionalOnMissingBean.class)) {
			for (String name : annotation.name()) {
				if (registry.containsBeanDefinition(name)) {
					return false;
				}
			}
			Class<?>[] types = annotation.value();
			if (types.length == 0 && annotation.name().length == 0) {
				if (!(element instanceof Method method) || method.getReturnType() == void.class) {
					throw new IllegalArgumentException(
						"@ConditionalOnMissingBean requires a type or name, or a method with a non-void return type: " + element);
				}
				types = new Class<?>[]{method.getReturnType()};
			}
			for (Class<?> type : types) {
				if (registry.containsBeanDefinitionOfType(type)) {
					return false;
				}
			}
		}
		return true;
	}

}
