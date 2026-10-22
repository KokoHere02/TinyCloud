package org.springframework.boot.testfixture.bootapplication.override;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;

public class OverrideFixtures {
    @SpringBootApplication
    @ComponentScan("org.springframework.boot.testfixture.web")
    public static class ExplicitApplication {}

    @SpringBootApplication
    @ComponentScan("org.springframework.boot.testfixture.web")
    @ComponentScan("org.springframework.boot.testfixture.bootapplication.extra")
    @ComponentScan("org.springframework.boot.testfixture.web")
    public static class RepeatedApplication {}

    @SpringBootApplication
    @ComponentScan("org.springframework.boot.testfixture.web")
    public static class CustomMvcApplication {
        @Bean public RequestMappingHandlerAdapter userHandlerAdapter() {
            return new RequestMappingHandlerAdapter();
        }
    }

    @Component("unexpectedLocalBootComponent") public static class UnexpectedLocalComponent {}
}
