package org.springframework.context.annotation;

import java.lang.reflect.AnnotatedElement;

public interface Condition {

    default ConditionPhase getPhase() {
        return ConditionPhase.PARSE_CONFIGURATION;
    }

    boolean matches(
            ConditionContext context,
            AnnotatedElement element);
}
