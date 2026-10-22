package org.springframework.testfixture.scan.defaultpkg;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.stereotype.Component;

public class DefaultFixtures {
    @Retention(RetentionPolicy.RUNTIME) @ComponentScan
    public @interface DefaultScan {}

    @Retention(RetentionPolicy.RUNTIME) @ComponentScan("org.springframework.testfixture.scan.alpha")
    public @interface AlphaScan {}

    @DefaultScan public static class DefaultRoot {}
    @ComponentScan({"", " "}) public static class BlankRoot {}
    @AlphaScan @ComponentScan public static class OverrideDefaultRoot {}
    @Component("defaultComponent") public static class DefaultComponent {}
}
