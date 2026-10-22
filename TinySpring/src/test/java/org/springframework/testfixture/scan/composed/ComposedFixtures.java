package org.springframework.testfixture.scan.composed;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

public class ComposedFixtures {
    @Retention(RetentionPolicy.RUNTIME)
    @Configuration
    @ComponentScan("org.springframework.testfixture.scan.beta")
    public @interface FeatureConfiguration {}

    @FeatureConfiguration
    public static class FeatureConfig {
        @Bean public String featureValue() { return "feature"; }
    }
    @Component("composedNeighbor") public static class Neighbor {}
}
