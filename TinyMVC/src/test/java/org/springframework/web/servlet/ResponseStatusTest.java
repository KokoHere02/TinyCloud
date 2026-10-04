package org.springframework.web.servlet;

import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.ControllerAdvice;
import org.springframework.web.annotations.*;
import org.springframework.web.method.*;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import static org.junit.Assert.*;

public class ResponseStatusTest {
    // ResponseStatusResolver validates metadata at registration, then resolves it at invocation.
    @ResponseStatus(202) public static class ClassStatus {
        public void inheritedStatus() { }
        @ResponseStatus(201) public void overrideStatus() { }
    }
    public static class Methods {
        public void unannotated() { }
        @ResponseStatus(204) @ResponseBody public String json() { return "must not be written"; }
        @ResponseStatus(204) public String view() { return "must-not-render"; }
    }
    @Controller public static class BadRoute {
        @RequestMapping("/bad") @ResponseStatus(999) public void run() { }
    }
    @Controller @ResponseStatus(199) public static class BadClass {
        @RequestMapping("/bad") public void run() { }
    }
    @ControllerAdvice public static class BadAdvice {
        @ExceptionHandler(Exception.class) @ResponseStatus(999) public void handle() { }
    }
    @Controller @ResponseStatus(999) public static class InvalidClassWithValidOverride {
        @RequestMapping("/bad") @ResponseStatus(201) public void run() { }
    }
    @ControllerAdvice @ResponseStatus(999) public static class InvalidAdviceClassWithValidOverride {
        @ExceptionHandler(Exception.class) @ResponseStatus(400) public void handle() { }
    }
    @Controller public static class IgnoredMethods {
        @RequestMapping("/valid") @ResponseStatus(200) public void run() { }
        @ResponseStatus(999) public void helper() { }
        @RequestMapping("/static") @ResponseStatus(999) public static void ignored() { }
    }
    public static class BoundaryCodes {
        @ResponseStatus(200) public void lower() { }
        @ResponseStatus(599) public void upper() { }
        @ResponseStatus(199) public void below() { }
        @ResponseStatus(600) public void above() { }
    }
    private ModelAndView process(Class<?> type, String method, Object value, MockMvcExchange exchange) throws Exception {
        return new HandlerMethodReturnValueProcessor().process(value, type.getMethod(method), type,
            exchange.request, exchange.response);
    }
    private void registerRoute(Class<?> type) throws Exception {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerBeanDefinition("controller", new BeanDefinition(type));
        RequestMappingHandlerMapping mapping = new RequestMappingHandlerMapping();
        mapping.setBeanFactory(factory);
        mapping.afterPropertiesSet();
    }
    @Test public void methodStatusOverridesClassStatus() throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/status");
        process(ClassStatus.class, "overrideStatus", null, exchange);
        assertEquals(201, exchange.status);
    }
    @Test public void classStatusAppliesWhenMethodHasNoAnnotation() throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/status");
        process(ClassStatus.class, "inheritedStatus", null, exchange);
        assertEquals(202, exchange.status);
    }
    @Test public void noAnnotationPreservesExistingStatus() throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/status");
        exchange.status = 409;
        process(Methods.class, "unannotated", null, exchange);
        assertEquals(409, exchange.status);
    }
    @Test public void noContentDoesNotSerializeJson() throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/status");
        assertNull(process(Methods.class, "json", "must not be written", exchange));
        assertEquals(204, exchange.status);
        assertEquals("", exchange.body());
    }
    @Test public void noContentDoesNotReturnAViewToRender() throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/status");
        assertNull(process(Methods.class, "view", "must-not-render", exchange));
        assertEquals(204, exchange.status);
    }
    @Test public void committedResponseDoesNotReceiveAnotherSetStatus() throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/status");
        exchange.status = 202;
        exchange.committed = true;
        // The test double deliberately records setStatus even when committed, detecting the attempted call.
        process(ClassStatus.class, "overrideStatus", null, exchange);
        assertEquals(202, exchange.status);
    }
    @Test public void invalidRouteStatusFailsAtRegistration() {
        assertThrows(BeansException.class, () -> registerRoute(BadRoute.class));
    }
    @Test public void invalidClassStatusFailsAtRegistration() {
        assertThrows(BeansException.class, () -> registerRoute(BadClass.class));
    }
    @Test public void invalidAdviceHandlerStatusFailsAtRegistration() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerBeanDefinition("advice", new BeanDefinition(BadAdvice.class));
        ExceptionHandlerExceptionResolver resolver = new ExceptionHandlerExceptionResolver();
        resolver.setBeanFactory(factory);
        assertThrows(BeansException.class, resolver::afterPropertiesSet);
    }
    @Test public void validMethodDoesNotHideInvalidClassDeclaration() {
        assertThrows(BeansException.class, () -> registerRoute(InvalidClassWithValidOverride.class));
        assertThrows(BeansException.class,
            () -> new ExceptionHandlerMethodResolver(InvalidAdviceClassWithValidOverride.class));
    }
    @Test public void ordinaryAndStaticMethodsDoNotParticipateInRouteValidation() throws Exception {
        registerRoute(IgnoredMethods.class);
    }
    @Test public void allowedRangeIncludes200And599AndRejectsAdjacentValues() throws Exception {
        ResponseStatusResolver resolver = new ResponseStatusResolver();
        resolver.validate(BoundaryCodes.class.getMethod("lower"), BoundaryCodes.class);
        resolver.validate(BoundaryCodes.class.getMethod("upper"), BoundaryCodes.class);
        assertEquals(Integer.valueOf(200), resolver.resolveStatus(BoundaryCodes.class.getMethod("lower"), BoundaryCodes.class));
        assertEquals(Integer.valueOf(599), resolver.resolveStatus(BoundaryCodes.class.getMethod("upper"), BoundaryCodes.class));
        for (String method : new String[]{"below", "above"}) {
            BeansException failure = assertThrows(BeansException.class,
                () -> resolver.validate(BoundaryCodes.class.getMethod(method), BoundaryCodes.class));
            assertTrue(failure.getMessage().contains(method));
        }
    }
}
