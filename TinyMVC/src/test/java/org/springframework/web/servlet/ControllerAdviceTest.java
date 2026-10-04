package org.springframework.web.servlet;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.ControllerAdvice;
import org.springframework.web.annotations.*;
import org.springframework.web.bind.NoHandlerFoundException;
import org.springframework.web.method.*;
import org.springframework.web.servlet.mvc.method.annotation.*;
import jakarta.servlet.http.HttpServletResponse;
import static org.junit.Assert.*;

public class ControllerAdviceTest {
    @Controller public static class Local {
        @RequestMapping("/local") public void run() { throw new IllegalArgumentException(); }
        @ExceptionHandler(Exception.class) @ResponseBody public String handle() { return "local"; }
    }
    @Controller public static class Routes {
        @RequestMapping("/global") public void global() { throw new NumberFormatException(); }
        @RequestMapping("/io") public void io() throws IOException { throw new IOException(); }
        @RequestMapping("/fallback") public void fallback() { throw new IllegalStateException(); }
        @RequestMapping("/broken") public void broken() { throw new UnsupportedOperationException("original"); }
    }
    @ControllerAdvice(order=-20) @ResponseBody public static class Early {
        @ExceptionHandler(IllegalArgumentException.class) public String handle() { return "early"; }
        @RequestMapping("/not-a-route") public String notARoute() { return "incorrect"; }
    }
    @ControllerAdvice(order=20) @ResponseBody public static class Late {
        @ExceptionHandler(NumberFormatException.class) public String handle() { return "late"; }
    }
    @ControllerAdvice @ResponseBody public static class Alpha {
        @ExceptionHandler(IOException.class) public String handle() { return "alpha"; }
    }
    @ControllerAdvice @ResponseBody public static class Beta {
        @ExceptionHandler(IOException.class) public String handle() { return "beta"; }
    }
    @ControllerAdvice @ResponseBody public static class Missing {
        @ExceptionHandler(NoHandlerFoundException.class) public String handle(HttpServletResponse response) {
            response.setStatus(404); return "global-not-found";
        }
    }
    @ControllerAdvice public static class Broken {
        final IllegalStateException failure = new IllegalStateException("advice failed");
        @ExceptionHandler(UnsupportedOperationException.class) public void handle() { throw failure; }
    }
    private static class Harness extends DispatcherServlet {
        final DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        Harness(Class<?>... types) throws Exception {
            for (Class<?> type : types) factory.registerBeanDefinition(type.getSimpleName(), new BeanDefinition(type));
            RequestMappingHandlerMapping mapping = new RequestMappingHandlerMapping();
            mapping.setBeanFactory(factory); mapping.afterPropertiesSet();
            RequestMappingHandlerAdapter adapter = new RequestMappingHandlerAdapter();
            adapter.setBeanFactory(factory);
            ExceptionHandlerExceptionResolver advice = new ExceptionHandlerExceptionResolver();
            advice.setBeanFactory(factory); advice.afterPropertiesSet();
            Map<String,HandlerExceptionResolver> resolvers = new LinkedHashMap<>();
            resolvers.put("default", new DefaultHandlerExceptionResolver());
            resolvers.put("advice", advice);
            ApplicationContext context = (ApplicationContext) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{ApplicationContext.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("getBeansOfType")) throw new AssertionError(method.getName());
                    if (args[0] == HandlerMapping.class) return Map.of("mapping", mapping);
                    if (args[0] == HandlerAdapter.class) return Map.of("adapter", adapter);
                    if (args[0] == HandlerExceptionResolver.class) return resolvers;
                    return Map.of();
                });
            advice.setApplicationContext(context);
            onRefresh(context);
        }
        MockMvcExchange send(String path) throws Exception {
            MockMvcExchange exchange = new MockMvcExchange(path);
            doDispatcher(exchange.request, exchange.response);
            return exchange;
        }
    }
    @Test public void componentScanRegistersAdviceNamesAndFiltersNonConcreteTypes() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        new ClassPathBeanDefinitionScanner(factory).doScan("org.springframework.testfixture.mvc.advicescan");
        assertTrue(factory.containsBeanDefinition("globalErrors"));
        assertTrue(factory.containsBeanDefinition("defaultAdvice"));
        assertTrue(factory.containsBeanDefinition("blankAdvice"));
        assertFalse(factory.containsBeanDefinition("namedAdvice"));
        assertFalse(factory.containsBeanDefinition("abstractAdvice"));
        assertFalse(factory.containsBeanDefinition("plain"));
    }
    @Test public void localParentHandlerWinsOverGlobalSpecificHandler() throws Exception {
        assertEquals("\"local\"", new Harness(Local.class, Early.class, Late.class).send("/local").body());
    }
    @Test public void adviceOrderWinsBeforeExceptionSpecificityAcrossAdviceClasses() throws Exception {
        for (Class<?>[] order : new Class<?>[][]{{Routes.class, Late.class, Early.class}, {Early.class, Routes.class, Late.class}}) {
            MockMvcExchange exchange = new Harness(order).send("/global");
            assertEquals("\"early\"", exchange.body());
            assertEquals("application/json", exchange.contentType);
        }
    }
    @Test public void equalOrderUsesBeanNameDeterministically() throws Exception {
        for (Class<?>[] order : new Class<?>[][]{{Routes.class, Beta.class, Alpha.class}, {Alpha.class, Routes.class, Beta.class}}) {
            assertEquals("\"alpha\"", new Harness(order).send("/io").body());
        }
    }
    @Test public void missingHandlerCanReachGlobalAdvice() throws Exception {
        MockMvcExchange exchange = new Harness(Routes.class, Missing.class).send("/missing");
        assertEquals(404, exchange.status);
        assertEquals("\"global-not-found\"", exchange.body());
    }
    @Test public void adviceMethodsAreNotRequestRoutes() throws Exception {
        MockMvcExchange exchange = new Harness(Routes.class, Early.class, Missing.class).send("/not-a-route");
        assertEquals(404, exchange.status);
        assertEquals("\"global-not-found\"", exchange.body());
    }
    @Test public void noGlobalMatchFallsThroughToDefault() throws Exception {
        MockMvcExchange exchange = new Harness(Routes.class, Early.class).send("/fallback");
        assertEquals(500, exchange.status);
        assertTrue(exchange.body().contains("Server Error"));
    }
    @Test public void failingAdviceFallsThroughAndPreservesOriginalException() throws Exception {
        Harness harness = new Harness(Routes.class, Broken.class);
        MockMvcExchange exchange = harness.send("/broken");
        assertEquals(500, exchange.status);
        Broken broken = harness.factory.getBean(Broken.class);
        assertEquals(1, broken.failure.getSuppressed().length);
        assertEquals("original", broken.failure.getSuppressed()[0].getMessage());
    }
}
