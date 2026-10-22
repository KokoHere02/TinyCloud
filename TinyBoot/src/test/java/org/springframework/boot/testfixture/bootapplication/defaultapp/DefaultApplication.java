package org.springframework.boot.testfixture.bootapplication.defaultapp;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class DefaultApplication {
    @Bean public GreetingService greetingService() { return new GreetingService(); }

    public static class GreetingService {
        @Value("${boot.application.greeting:hello}") private String greeting;
        public String greeting() { return greeting; }
    }
}
