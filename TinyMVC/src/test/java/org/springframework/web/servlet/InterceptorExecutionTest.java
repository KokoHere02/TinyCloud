package org.springframework.web.servlet;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.Test;
import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.web.HandlerInterceptor;
import org.springframework.web.servlet.handler.BeanNameUrlHandlerMapping;
import org.springframework.web.servlet.mvc.Controller;
import org.springframework.web.servlet.mvc.SimpleControllerHandlerAdapter;

import static org.junit.Assert.*;

public class InterceptorExecutionTest {
    private final List<String> events = new ArrayList<>();

    private class RecordingInterceptor implements HandlerInterceptor {
        final String name;
        boolean allow = true;
        Exception preFailure;
        Exception postFailure;
        boolean cleanupFails;
        final List<Exception> completionErrors = new ArrayList<>();
        ModelAndView receivedView;

        RecordingInterceptor(String name) { this.name = name; }

        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
                throws Exception {
            events.add(name + ".pre");
            if (preFailure != null) throw preFailure;
            return allow;
        }

        @Override
        public void postHandle(HttpServletRequest request, HttpServletResponse response,
                               Object handler, ModelAndView view) throws Exception {
            events.add(name + ".post");
            receivedView = view;
            if (postFailure != null) throw postFailure;
        }

        @Override
        public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                    Object handler, Exception error) {
            events.add(name + ".after");
            completionErrors.add(error);
            if (cleanupFails) throw new IllegalStateException("cleanup failure");
        }
    }

    // Only handler lookup is supplied by the fixture; dispatch and cleanup use production code.
    private static class DispatchFixture extends DispatcherServlet {
        final HandlerExecutionChain chain;
        DispatchFixture(Controller controller, HandlerInterceptor... interceptors) {
            chain = new HandlerExecutionChain(controller);
            for (HandlerInterceptor interceptor : interceptors) chain.addInterceptor(interceptor);
        }
        @Override protected HandlerExecutionChain getHandler(HttpServletRequest request) { return chain; }
        @Override protected HandlerAdapter getHandlerAdapter(Object handler) {
            return new SimpleControllerHandlerAdapter();
        }
        void dispatch() throws Exception { doDispatcher(null, null); }
    }

    private Controller controller() {
        return (request, response) -> { events.add("controller"); return null; };
    }

    @Test
    public void normalDispatchRunsPreForwardAndPostAndCompletionInReverse() throws Exception {
        RecordingInterceptor a = new RecordingInterceptor("A");
        RecordingInterceptor b = new RecordingInterceptor("B");
        new DispatchFixture(controller(), a, b).dispatch();
        assertEquals(List.of("A.pre", "B.pre", "controller", "B.post", "A.post", "B.after", "A.after"), events);
        assertEquals(Arrays.asList((Exception) null), a.completionErrors);
        assertEquals(Arrays.asList((Exception) null), b.completionErrors);
    }

    @Test
    public void falseFromSecondPreCleansOnlyFirstExactlyOnce() throws Exception {
        RecordingInterceptor a = new RecordingInterceptor("A");
        RecordingInterceptor b = new RecordingInterceptor("B");
        RecordingInterceptor c = new RecordingInterceptor("C");
        b.allow = false;
        new DispatchFixture(controller(), a, b, c).dispatch();
        assertEquals(List.of("A.pre", "B.pre", "A.after"), events);
        assertEquals(Arrays.asList((Exception) null), a.completionErrors);
        assertTrue(b.completionErrors.isEmpty());
        assertTrue(c.completionErrors.isEmpty());
    }

    @Test
    public void falseFromFirstPreSkipsControllerAndAllCleanup() throws Exception {
        RecordingInterceptor a = new RecordingInterceptor("A");
        a.allow = false;
        new DispatchFixture(controller(), a, new RecordingInterceptor("B")).dispatch();
        assertEquals(List.of("A.pre"), events);
    }

    @Test
    public void preExceptionCleansOnlyPreviouslySuccessfulInterceptors() {
        RecordingInterceptor a = new RecordingInterceptor("A");
        RecordingInterceptor b = new RecordingInterceptor("B");
        b.preFailure = new Exception("pre failed");
        DispatchFixture servlet = new DispatchFixture(controller(), a, b, new RecordingInterceptor("C"));
        assertSame(b.preFailure, assertThrows(Exception.class, servlet::dispatch));
        assertEquals(List.of("A.pre", "B.pre", "A.after"), events);
        assertSame(b.preFailure, a.completionErrors.get(0));
        assertTrue(b.completionErrors.isEmpty());
    }

    @Test
    public void controllerExceptionSkipsPostAndReachesAllCompletionCallbacks() {
        RecordingInterceptor a = new RecordingInterceptor("A");
        RecordingInterceptor b = new RecordingInterceptor("B");
        Exception failure = new Exception("controller failed");
        DispatchFixture servlet = new DispatchFixture((request, response) -> {
            events.add("controller");
            throw failure;
        }, a, b);
        assertSame(failure, assertThrows(Exception.class, servlet::dispatch));
        assertEquals(List.of("A.pre", "B.pre", "controller", "B.after", "A.after"), events);
        assertSame(failure, a.completionErrors.get(0));
        assertSame(failure, b.completionErrors.get(0));
    }

    @Test
    public void postExceptionStillRunsAllCompletionCallbacks() {
        RecordingInterceptor a = new RecordingInterceptor("A");
        RecordingInterceptor b = new RecordingInterceptor("B");
        b.postFailure = new Exception("post failed");
        DispatchFixture servlet = new DispatchFixture(controller(), a, b);
        assertSame(b.postFailure, assertThrows(Exception.class, servlet::dispatch));
        assertEquals(List.of("A.pre", "B.pre", "controller", "B.post", "B.after", "A.after"), events);
        assertSame(b.postFailure, a.completionErrors.get(0));
        assertSame(b.postFailure, b.completionErrors.get(0));
    }

    @Test
    public void cleanupFailureDoesNotMaskOriginalFailureOrPreventOtherCleanup() {
        RecordingInterceptor a = new RecordingInterceptor("A");
        RecordingInterceptor b = new RecordingInterceptor("B");
        b.cleanupFails = true;
        Exception failure = new Exception("original failure");
        DispatchFixture servlet = new DispatchFixture((request, response) -> { throw failure; }, a, b);
        assertSame(failure, assertThrows(Exception.class, servlet::dispatch));
        assertEquals(List.of("A.pre", "B.pre", "B.after", "A.after"), events);
        assertSame(failure, a.completionErrors.get(0));
        servlet.chain.triggerAfterCompletion(null, null, failure);
        assertEquals(1, a.completionErrors.size());
        assertEquals(1, b.completionErrors.size());
    }

    @Test
    public void viewProcessingFailureOccursAfterPostAndIsPassedToCompletion() {
        RecordingInterceptor a = new RecordingInterceptor("A");
        ModelAndView view = new ModelAndView();
        DispatchFixture servlet = new DispatchFixture((request, response) -> view, a);
        ServletException failure = assertThrows(ServletException.class, servlet::dispatch);
        assertEquals("View name must not be empty", failure.getMessage());
        assertSame(view, a.receivedView);
        assertSame(failure, a.completionErrors.get(0));
        assertEquals(List.of("A.pre", "A.post", "A.after"), events);
    }

    @Test
    public void errorIsWrappedAndStillTriggersCleanup() {
        RecordingInterceptor a = new RecordingInterceptor("A");
        AssertionError failure = new AssertionError("handler error");
        DispatchFixture servlet = new DispatchFixture((request, response) -> { throw failure; }, a);
        ServletException wrapped = assertThrows(ServletException.class, servlet::dispatch);
        assertSame(failure, wrapped.getCause());
        assertSame(wrapped, a.completionErrors.get(0));
        assertEquals(List.of("A.pre", "A.after"), events);
    }

    @Test
    public void noInterceptorsStillExecutesController() throws Exception {
        new DispatchFixture(controller()).dispatch();
        assertEquals(List.of("controller"), events);
    }

    @Test
    public void mappingRegistersInterceptorsAndCreatesIndependentRequestChains() throws Exception {
        ClassPathXmlApplicationContext context = new ClassPathXmlApplicationContext("classpath:mvc/dispatcher.xml");
        try {
            BeanNameUrlHandlerMapping mapping = context.getBean("handlerMapping", BeanNameUrlHandlerMapping.class);
            RecordingInterceptor a = new RecordingInterceptor("A");
            List<HandlerInterceptor> registered = new ArrayList<>(List.of(a));
            mapping.setInterceptors(registered);
            registered.clear(); // Changing the caller's list must not change registered interceptors.
            HttpServletRequest request = (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(), new Class<?>[] {HttpServletRequest.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getRequestURI" -> "/app/hello";
                    case "getContextPath" -> "/app";
                    default -> throw new AssertionError(method.getName());
                });
            HandlerExecutionChain first = mapping.getHandler(request);
            HandlerExecutionChain second = mapping.getHandler(request);
            assertNotSame(first, second);
            assertSame(context.getBean("/hello"), first.getHandler());
            assertEquals(List.of(a), first.getInterceptorList());
            assertEquals(List.of(a), second.getInterceptorList());
            assertTrue(first.applyPreHandle(request, null, first.getHandler()));
            assertTrue(second.applyPreHandle(request, null, second.getHandler()));
            first.triggerAfterCompletion(request, null, null);
            second.triggerAfterCompletion(request, null, null);
            assertEquals(List.of("A.pre", "A.pre", "A.after", "A.after"), events);
        } finally {
            context.close();
        }
    }
}
