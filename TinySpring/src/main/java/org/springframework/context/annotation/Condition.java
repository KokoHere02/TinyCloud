package org.springframework.context.annotation;

import java.lang.reflect.AnnotatedElement;

public interface Condition {

    boolean matches(
            ConditionContext context,
            AnnotatedElement element);
}