package org.springframework.web.servlet;

import java.util.List;
import java.util.Map;
import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.stereotype.Controller;
import org.springframework.web.annotations.PathVariable;
import org.springframework.web.annotations.RequestBody;
import org.springframework.web.annotations.RequestMapping;
import org.springframework.web.annotations.RequestParam;
import org.springframework.web.enums.RequestMethod;
import org.springframework.web.matcher.PathPattern;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import static org.junit.Assert.*;

public class PathVariableMappingTest {
    @Controller public static class Duplicate {
        @RequestMapping(value="/users/{other}", method=RequestMethod.GET) public void duplicate() { }
    }
    @Controller public static class AllMethods {
        @RequestMapping("/users/{other}") public void all() { }
    }
    @Controller public static class WrongName {
        @RequestMapping("/users/{id}") public void bad(@PathVariable("other") Long id) { }
    }
    @Controller public static class BlankName {
        @RequestMapping("/users/{id}") public void bad(@PathVariable(" ") Long id) { }
    }
    @Controller public static class WrongType {
        @RequestMapping("/users/{id}") public void bad(@PathVariable("id") List<String> id) { }
    }
    @Controller public static class QueryConflict {
        @RequestMapping("/users/{id}") public void bad(@PathVariable("id") @RequestParam("id") Long id) { }
    }
    @Controller public static class BodyConflict {
        @RequestMapping("/users/{id}") public void bad(@PathVariable("id") @RequestBody Long id) { }
    }
    @Controller public static class Ambiguous {
        @RequestMapping("/items/{id}") public void first() { }
        @RequestMapping("/{type}/current") public void second() { }
    }
    @Controller public static class NeverConstruct {
        public NeverConstruct() { throw new AssertionError("Mapping must not instantiate controller"); }
        @RequestMapping("/lazy/{id}") public void find(@PathVariable("id") int id) { }
    }
    private RequestMappingHandlerMapping mapping(Class<?>... types) throws Exception {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        for (Class<?> type : types) factory.registerBeanDefinition(type.getSimpleName(), new BeanDefinition(type));
        RequestMappingHandlerMapping mapping = new RequestMappingHandlerMapping();
        mapping.setBeanFactory(factory);
        mapping.afterPropertiesSet();
        return mapping;
    }
    @Test public void renamedVariableCannotHideDuplicateRouteInEitherRegistrationOrder() {
        for (Class<?>[] order : new Class<?>[][]{
                {PathVariableBindingTest.Users.class, Duplicate.class},
                {Duplicate.class, PathVariableBindingTest.Users.class}}) {
            BeansException failure = assertThrows(BeansException.class, () -> mapping(order));
            assertTrue(failure.getMessage().contains("Ambiguous mapping"));
            assertTrue(failure.getMessage().contains("GET"));
            assertTrue(failure.getMessage().contains("duplicate"));
            assertTrue(failure.getMessage().contains("find"));
        }
    }
    @Test public void unrestrictedMethodDeclarationConflictsWithSpecificMethods() {
        assertThrows(BeansException.class, () -> mapping(PathVariableBindingTest.Users.class, AllMethods.class));
    }
    @Test public void invalidNamesTypesAndConflictingAnnotationsFailRegistration() {
        for (Class<?> type : new Class<?>[]{WrongName.class, BlankName.class, WrongType.class,
                QueryConflict.class, BodyConflict.class}) {
            assertThrows(type.getName(), BeansException.class, () -> mapping(type));
        }
    }
    @Test public void equallySpecificPatternsReportAmbiguityInsteadOfUsingScanOrder() throws Exception {
        RequestMappingHandlerMapping mapping = mapping(Ambiguous.class);
        MockMvcExchange exchange = new MockMvcExchange("/items/current");
        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> mapping.getHandler(exchange.request));
        assertTrue(failure.getMessage().contains("Ambiguous handler"));
        assertNull(exchange.attributes.get(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE));
    }
    @Test public void templateScanAndLookupDoNotInstantiateController() throws Exception {
        RequestMappingHandlerMapping mapping = mapping(NeverConstruct.class);
        MockMvcExchange exchange = new MockMvcExchange("/lazy/7");
        HandlerMethod handler = (HandlerMethod) mapping.getHandler(exchange.request).getHandler();
        assertEquals(NeverConstruct.class.getMethod("find", int.class), handler.getMethod());
        assertEquals(Map.of("id", "7"), exchange.attributes.get(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE));
    }
    @Test public void malformedAndRepeatedVariableDeclarationsAreRejected() {
        for (String pattern : new String[]{"/{id}/{id}", "/{id", "/id}", "/{}", "/{1id}", "/prefix{id}"}) {
            assertThrows(pattern, IllegalArgumentException.class, () -> new PathPattern(pattern));
        }
    }
    @Test public void duplicateTemplateFailsActualXmlContextStartup() {
        BeansException failure = assertThrows(BeansException.class,
            () -> new ClassPathXmlApplicationContext("classpath:mvc/path-variable-duplicate.xml"));
        StringBuilder messages = new StringBuilder();
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) messages.append(cause.getMessage());
        assertTrue(messages.toString(), messages.toString().contains("Ambiguous mapping"));
        assertTrue(messages.toString().contains("GET"));
    }
}
