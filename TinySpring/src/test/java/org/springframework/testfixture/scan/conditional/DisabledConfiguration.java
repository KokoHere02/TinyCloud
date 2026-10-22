package org.springframework.testfixture.scan.conditional;

import java.lang.reflect.AnnotatedElement;

import org.springframework.context.annotation.*;

@Configuration
@Conditional(DisabledConfiguration.Never.class)
public class DisabledConfiguration {
    public DisabledConfiguration() { throw new AssertionError("Disabled configuration must not be instantiated"); }
    @Bean public String disabledScanValue() { throw new AssertionError(); }

    public static class Never implements Condition {
        @Override public boolean matches(ConditionContext context, AnnotatedElement element) { return false; }
    }
}
