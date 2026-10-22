package org.springframework.core.annotation;

import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Finds direct and composed annotations without following annotation cycles indefinitely. */
public final class AnnotationUtils {
    private AnnotationUtils() {}

    public static <A extends Annotation> List<A> findAnnotations(AnnotatedElement element, Class<A> type) {
        List<A> result = new ArrayList<>();
        collect(element, type, new HashSet<>(), result);
        return List.copyOf(result);
    }

    private static <A extends Annotation> void collect(AnnotatedElement element, Class<A> type,
            Set<Class<? extends Annotation>> path, List<A> result) {
        // Also expand the container of a repeatable annotation at every meta-annotation level.
        Collections.addAll(result, element.getAnnotationsByType(type));
        for (Annotation annotation : element.getAnnotations()) {
            Class<? extends Annotation> annotationType = annotation.annotationType();
            if (!annotationType.getName().startsWith("java.lang.annotation.") && path.add(annotationType)) {
                collect(annotationType, type, path, result);
                path.remove(annotationType);
            }
        }
    }
}
