package org.springframework.testfixture.scan.alpha;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

public class AlphaFixtures {
    public static int configurationCreations;
    public static int productCreations;

    @Component("alphaComponent") public static class AlphaComponent {}

    @Configuration("alphaConfiguration")
    @ComponentScan("org.springframework.testfixture.scan.alpha")
    public static class AlphaConfiguration {
        public AlphaConfiguration() { configurationCreations++; }
        @Bean public AlphaProduct alphaProduct() { productCreations++; return new AlphaProduct(); }
    }
    public static class AlphaProduct {}
}
