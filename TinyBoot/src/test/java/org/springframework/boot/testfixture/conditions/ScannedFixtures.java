package org.springframework.boot.testfixture.conditions;

import org.springframework.boot.autoconfigure.condition.ConditionalLifecycleTest.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

public class ScannedFixtures {
    @Component("disabledScanned") @ConditionalOnProperty(name = "never.enabled")
    public static class DisabledScanned {
        public DisabledScanned() { throw new AssertionError("Disabled scanned component created"); }
    }
    @Component("disabledScannedClass") @ConditionalOnClass(name = "missing.optional.Dependency")
    public static class DisabledScannedClass {
        public DisabledScannedClass() { throw new AssertionError("Missing class component created"); }
    }
    @Configuration("scannedFallback") @ConditionalOnMissingBean(Value.class)
    public static class ScannedFallback {
        public ScannedFallback() { throw new AssertionError("Fallback should back off"); }
        @Bean public Value scannedDefaultValue() { throw new AssertionError(); }
    }
    @Configuration
    public static class ScannedUser {
        @Bean public Value scannedUserValue() { return new Value("scanned user"); }
    }
}
