package org.springframework.web.servlet;

import java.io.IOException;
import java.lang.reflect.Method;
import jakarta.servlet.http.*;
import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.stereotype.Controller;
import org.springframework.web.annotations.ExceptionHandler;
import org.springframework.web.method.*;
import static org.junit.Assert.*;

public class ExceptionHandlerMethodTest {
    public static class Parent {
        @ExceptionHandler(IOException.class) public void io(IOException e) { }
    }
    public static class Handlers extends Parent {
        @ExceptionHandler(Exception.class) public void general(Exception e) { }
        @ExceptionHandler(IllegalArgumentException.class) public void argument(Exception e) { }
        @ExceptionHandler(NumberFormatException.class) public void number(NumberFormatException e) { }
    }
    @Controller public static class Duplicate {
        @ExceptionHandler(IOException.class) public void first() { }
        @ExceptionHandler(IOException.class) public void second() { }
    }
    public static class InvalidPrivate {
        @ExceptionHandler(IOException.class) private void handle() { }
    }
    public static class InvalidStatic {
        @ExceptionHandler(IOException.class) public static void handle() { }
    }
    public static class InvalidEmpty {
        @ExceptionHandler({}) public void handle() { }
    }
    public static class InvalidParameter {
        @ExceptionHandler(IOException.class) public void handle(String value) { }
    }
    public static class InvalidMultiType {
        @ExceptionHandler({IOException.class, IllegalArgumentException.class})
        public void handle(IOException e) { }
    }
    public static class MultiType {
        @ExceptionHandler({IOException.class, IllegalArgumentException.class})
        public void handle(Exception e) { }
    }
    @Controller public static class NeverConstruct {
        public NeverConstruct() { throw new AssertionError("Scanning instantiated controller"); }
        @ExceptionHandler(Exception.class) public void handle() { }
    }
    public static class Invocations {
        int calls;
        final IOException checked = new IOException("handler failed");
        final IllegalStateException runtime = new IllegalStateException("handler failed");
        final AssertionError error = new AssertionError("fatal");
        public Object[] reordered(HttpServletResponse response, Exception exception, HttpServletRequest request) {
            calls++; return new Object[]{response, exception, request};
        }
        public String noArgs() { calls++; return "done"; }
        public void checked() throws IOException { throw checked; }
        public void runtime() { throw runtime; }
        public void error() { throw error; }
    }

    @Test public void exactTypeWinsOverRegisteredParents() throws Exception {
        Method selected = new ExceptionHandlerMethodResolver(Handlers.class).resolveMethod(new NumberFormatException());
        assertEquals(Handlers.class.getMethod("number", NumberFormatException.class), selected);
    }
    @Test public void nearestParentAndInheritedMethodsAreSupported() throws Exception {
        ExceptionHandlerMethodResolver resolver = new ExceptionHandlerMethodResolver(Handlers.class);
        assertEquals(Handlers.class.getMethod("argument", Exception.class), resolver.resolveMethod(new ChildArgument()));
        assertEquals(Parent.class.getMethod("io", IOException.class), resolver.resolveMethod(new IOException()));
        assertEquals(Handlers.class.getMethod("general", Exception.class), resolver.resolveMethod(new Exception()));
    }
    private static class ChildArgument extends IllegalArgumentException { }
    @Test public void noMatchDoesNotSearchCauseChain() {
        ExceptionHandlerMethodResolver resolver = new ExceptionHandlerMethodResolver(Parent.class);
        assertNull(resolver.resolveMethod(new IllegalStateException(new IOException())));
    }
    @Test public void duplicateDeclarationsReportBothMethods() {
        BeansException failure = assertThrows(BeansException.class, () -> new ExceptionHandlerMethodResolver(Duplicate.class));
        assertTrue(failure.getMessage().contains("first"));
        assertTrue(failure.getMessage().contains("second"));
        assertTrue(failure.getMessage().contains(IOException.class.getName()));
    }
    @Test public void invalidVisibilityStaticEmptyAndParametersAreRejected() {
        for (Class<?> type : new Class<?>[]{InvalidPrivate.class, InvalidStatic.class, InvalidEmpty.class,
                InvalidParameter.class, InvalidMultiType.class}) {
            assertThrows(type.getName(), BeansException.class, () -> new ExceptionHandlerMethodResolver(type));
        }
    }
    @Test public void oneMethodCanHandleSeveralCompatibleExceptionTypes() throws Exception {
        ExceptionHandlerMethodResolver resolver = new ExceptionHandlerMethodResolver(MultiType.class);
        Method expected = MultiType.class.getMethod("handle", Exception.class);
        assertEquals(expected, resolver.resolveMethod(new IOException()));
        assertEquals(expected, resolver.resolveMethod(new IllegalArgumentException()));
    }
    @Test public void startupScanDoesNotInstantiateControllers() throws Exception {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerBeanDefinition("controller", new BeanDefinition(NeverConstruct.class));
        ExceptionHandlerExceptionResolver resolver = new ExceptionHandlerExceptionResolver();
        resolver.setBeanFactory(factory);
        resolver.afterPropertiesSet();
        assertNull(factory.getSingleton("controller"));
    }
    @Test public void invokerBindsInDeclarationOrderAndPreservesIdentity() throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/test");
        Invocations target = new Invocations();
        Exception original = new IOException("original");
        Object[] result = (Object[]) new ExceptionHandlerMethodInvoker().invoke(target,
            Invocations.class.getMethod("reordered", HttpServletResponse.class, Exception.class, HttpServletRequest.class),
            original, exchange.request, exchange.response);
        assertArrayEquals(new Object[]{exchange.response, original, exchange.request}, result);
        assertEquals(1, target.calls);
    }
    @Test public void invokerSupportsNoArguments() throws Exception {
        Invocations target = new Invocations();
        assertEquals("done", new ExceptionHandlerMethodInvoker().invoke(target,
            Invocations.class.getMethod("noArgs"), new Exception(), null, null));
        assertEquals(1, target.calls);
    }
    @Test public void invokerUnwrapsCheckedRuntimeAndErrorWithoutReplacingThem() {
        Invocations target = new Invocations();
        ExceptionHandlerMethodInvoker invoker = new ExceptionHandlerMethodInvoker();
        assertSame(target.checked, assertThrows(IOException.class,
            () -> invoker.invoke(target, Invocations.class.getMethod("checked"), new Exception(), null, null)));
        assertSame(target.runtime, assertThrows(IllegalStateException.class,
            () -> invoker.invoke(target, Invocations.class.getMethod("runtime"), new Exception(), null, null)));
        assertSame(target.error, assertThrows(AssertionError.class,
            () -> invoker.invoke(target, Invocations.class.getMethod("error"), new Exception(), null, null)));
    }
}
