package org.springframework.context.annotation;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.reflect.AnnotatedElement;

import org.junit.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.core.env.StandardEnvironment;

import static org.junit.Assert.*;

public class ConditionEvaluatorTest {
    private final ConditionEvaluator evaluator = new ConditionEvaluator(new DefaultConditionContext(
        new StandardEnvironment(), getClass().getClassLoader(), new DefaultListableBeanFactory()));

    @Test
    public void directConditionalIsEvaluatedOnClassAndMethod() throws Exception {
        assertTrue(evaluator.shouldSkip(Disabled.class));
        assertTrue(evaluator.shouldSkip(Methods.class.getDeclaredMethod("disabled")));
    }

    @Test
    public void allConditionsMustMatch() {
        assertFalse(evaluator.shouldSkip(Enabled.class));
        assertTrue(evaluator.shouldSkip(Mixed.class));
        assertFalse(evaluator.shouldSkip(Methods.class));
    }

    @Test
    public void cyclicComposedAnnotationsTerminateAndStillDiscoverConditions() {
        assertTrue(evaluator.shouldSkip(Cyclic.class));
    }

    @Test
    public void duplicateConditionTypesAreEvaluatedOnceAgainstOriginalElement() {
        Recording.calls = 0;
        Recording.element = null;
        assertFalse(evaluator.shouldSkip(Recorded.class));
        assertEquals(1, Recording.calls);
        assertSame(Recorded.class, Recording.element);
    }

    @Test
    public void conditionConstructionFailureNamesTheCondition() {
        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> evaluator.shouldSkip(Broken.class));
        assertTrue(failure.getMessage().contains(BrokenCondition.class.getName()));
        assertNotNull(failure.getCause());
    }

    @Test
    public void phasesEvaluateOnlyTheirOwnConditionsAndDetectionDoesNotCallMatches() {
        Late.calls = 0;
        assertFalse(evaluator.shouldSkip(LateConfig.class, ConditionPhase.PARSE_CONFIGURATION));
        assertTrue(evaluator.hasConditions(LateConfig.class, ConditionPhase.REGISTER_BEAN));
        assertFalse(evaluator.hasConditions(LateConfig.class, ConditionPhase.PARSE_CONFIGURATION));
        assertEquals(0, Late.calls);
        assertTrue(evaluator.shouldSkip(LateConfig.class, ConditionPhase.REGISTER_BEAN));
        assertEquals(1, Late.calls);
        assertTrue(evaluator.shouldSkip(LateConfig.class));
        assertEquals(2, Late.calls);
    }

    public static class Late implements Condition {
        private static int calls;
        @Override public ConditionPhase getPhase() { return ConditionPhase.REGISTER_BEAN; }
        @Override public boolean matches(ConditionContext context, AnnotatedElement element) {
            calls++;
            return false;
        }
    }
    @Conditional(Late.class) public static class LateConfig {}

    public static class Always implements Condition {
        @Override public boolean matches(ConditionContext context, AnnotatedElement element) { return true; }
    }
    public static class Never implements Condition {
        @Override public boolean matches(ConditionContext context, AnnotatedElement element) { return false; }
    }
    public static class Recording implements Condition {
        private static int calls;
        private static AnnotatedElement element;
        @Override public boolean matches(ConditionContext context, AnnotatedElement candidate) {
            calls++;
            element = candidate;
            return true;
        }
    }
    public static class BrokenCondition implements Condition {
        public BrokenCondition() { throw new IllegalArgumentException("broken constructor"); }
        @Override public boolean matches(ConditionContext context, AnnotatedElement element) { return true; }
    }

    @Conditional(Never.class) public static class Disabled {}
    @Conditional(Always.class) public static class Enabled {}
    @Conditional({Always.class, Never.class}) public static class Mixed {}
    @Conditional(BrokenCondition.class) public static class Broken {}
    public static class Methods { @Conditional(Never.class) public void disabled() {} }

    @Retention(RetentionPolicy.RUNTIME) @CycleB
    public @interface CycleA {}
    @Retention(RetentionPolicy.RUNTIME) @CycleA @Conditional(Never.class)
    public @interface CycleB {}
    @CycleA public static class Cyclic {}

    @Retention(RetentionPolicy.RUNTIME) @Conditional(Recording.class)
    public @interface Record {}
    @Record @Conditional(Recording.class) public static class Recorded {}
}
