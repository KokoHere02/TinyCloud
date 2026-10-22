package org.springframework.boot;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.junit.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.testfixture.bootapplication.defaultapp.DefaultApplication;
import org.springframework.boot.testfixture.bootapplication.defaultapp.controllers.GreetingController;
import org.springframework.boot.testfixture.bootapplication.extra.ExtraComponent;
import org.springframework.boot.testfixture.bootapplication.override.OverrideFixtures;
import org.springframework.boot.testfixture.web.WebFixtures;
import org.springframework.boot.web.server.ServletWebServerFactory;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.mvc.OptionsHandlerAdapter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.junit.Assert.*;

public class SpringBootApplicationIntegrationTest {
    @Test
    public void annotationIsRuntimeVisibleAndContributesAllThreeMetaAnnotations() {
        assertTrue(DefaultApplication.class.isAnnotationPresent(SpringBootApplication.class));
        assertEquals(1, AnnotationUtils.findAnnotations(DefaultApplication.class, Configuration.class).size());
        assertEquals(1, AnnotationUtils.findAnnotations(DefaultApplication.class, ComponentScan.class).size());
        assertEquals(1, AnnotationUtils.findAnnotations(DefaultApplication.class, EnableAutoConfiguration.class).size());
    }

    @Test
    public void annotationOnlyApplicationScansSubpackagesBindsPropertiesAndServesHttp() throws Exception {
        ServletWebServerApplicationContext context = (ServletWebServerApplicationContext) SpringApplication.run(
            DefaultApplication.class, "--server.port=0", "--boot.application.greeting=from-environment");
        try {
            assertEquals(1, context.getBeansOfType(DefaultApplication.class).size());
            assertEquals(1, context.getBeansOfType(GreetingController.class).size());
            assertEquals(1, context.getBeansOfType(PropertySourcesPlaceholderConfigurer.class).size());
            assertEquals(1, context.getBeansOfType(ServletWebServerFactory.class).size());
            assertEquals(1, context.getBeansOfType(DispatcherServlet.class).size());
            assertEquals(1, context.getBeansOfType(RequestMappingHandlerMapping.class).size());
            HttpResponse<String> response = get(context, "/boot/greeting");
            assertEquals(200, response.statusCode());
            assertTrue(response.body().contains("from-environment"));
        } finally { context.close(); }
    }

    @Test
    public void annotationOnlyNonWebApplicationStillScansAndConfiguresValuesWithoutWebBeans() {
        ConfigurableApplicationContext context = SpringApplication.run(DefaultApplication.class,
            "--spring.main.web-application-type=none", "--boot.application.greeting=non-web");
        try {
            assertFalse(context instanceof ServletWebServerApplicationContext);
            assertEquals("non-web", context.getBean(DefaultApplication.GreetingService.class).greeting());
            assertEquals(1, context.getBeansOfType(GreetingController.class).size());
            assertEquals(1, context.getBeansOfType(PropertySourcesPlaceholderConfigurer.class).size());
            assertTrue(context.getBeansOfType(DispatcherServlet.class).isEmpty());
            assertTrue(context.getBeansOfType(ServletWebServerFactory.class).isEmpty());
        } finally { context.close(); }
    }

    @Test
    public void explicitScanOverridesBootDefaultPackageWithoutDisablingAutoConfiguration() throws Exception {
        ServletWebServerApplicationContext context = run(OverrideFixtures.ExplicitApplication.class);
        try {
            assertFalse(context.containsBean("unexpectedLocalBootComponent"));
            assertEquals(1, context.getBeansOfType(WebFixtures.ProbeController.class).size());
            assertEquals(1, context.getBeansOfType(DispatcherServlet.class).size());
            assertEquals(200, get(context, "/auto/hello").statusCode());
        } finally { context.close(); }
    }

    @Test
    public void repeatedExplicitScansOverrideDefaultAndDoNotDuplicateComponents() throws Exception {
        ServletWebServerApplicationContext context = run(OverrideFixtures.RepeatedApplication.class);
        try {
            assertFalse(context.containsBean("unexpectedLocalBootComponent"));
            assertEquals(1, context.getBeansOfType(WebFixtures.ProbeController.class).size());
            assertEquals(1, context.getBeansOfType(ExtraComponent.class).size());
            assertEquals(1, context.getBeansOfType(RequestMappingHandlerMapping.class).size());
            assertEquals(200, get(context, "/auto/hello").statusCode());
        } finally { context.close(); }
    }

    @Test
    public void composedBootEntryStillAllowsUserMvcComponentToReplaceDefault() throws Exception {
        ServletWebServerApplicationContext context = run(OverrideFixtures.CustomMvcApplication.class);
        try {
            assertSame(context.getBean("userHandlerAdapter"), context.getBean(RequestMappingHandlerAdapter.class));
            assertFalse(context.containsBean("requestMappingHandlerAdapter"));
            assertEquals(1, context.getBeansOfType(OptionsHandlerAdapter.class).size());
            assertEquals(200, get(context, "/auto/hello").statusCode());
        } finally { context.close(); }
    }

    private ServletWebServerApplicationContext run(Class<?> application) {
        return (ServletWebServerApplicationContext) SpringApplication.run(application, "--server.port=0");
    }

    private HttpResponse<String> get(ServletWebServerApplicationContext context, String path) throws Exception {
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build()) {
            return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"
                + context.getWebServer().getPort() + path)).timeout(Duration.ofSeconds(5)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        }
    }
}
