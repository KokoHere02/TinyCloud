package org.springframework.web.servlet;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.stereotype.Controller;
import org.springframework.web.HandlerInterceptor;
import org.springframework.web.annotations.*;
import org.springframework.web.bind.RequestParameterException;
import org.springframework.web.enums.RequestMethod;
import org.springframework.web.method.*;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.Assert.*;

/** Real XML lifecycle, mapping, invocation, exception resolvers and response rendering. */
public class ExceptionHandlerIntegrationTest {
    @Controller public static class JsonController {
        int calls;
        int handled;
        Object expected;
        Exception seen;
        HttpServletRequest seenRequest;
        final NumberFormatException failure = new NumberFormatException("bad number");
        @RequestMapping("/json") public String run() { calls++; throw failure; }
        @ExceptionHandler(NumberFormatException.class) @ResponseBody
        public Map<String, Object> specific(HttpServletResponse response, NumberFormatException e, HttpServletRequest request) {
            handled++; seen = e; seenRequest = request;
            response.setStatus(422);
            return Map.of("message", "数字错误", "sameInstance", this == expected);
        }
        @ExceptionHandler(Exception.class) @ResponseBody
        public String broad(Exception e) { throw new AssertionError("Exact handler must win"); }
    }
    @Controller public static class PrototypeController {
        int calls;
        @RequestMapping("/prototype") public String run() {
            calls++; throw new IllegalArgumentException("prototype");
        }
        @ExceptionHandler(IllegalArgumentException.class) @ResponseBody
        public Map<String, Object> handle() { return Map.of("calls", calls); }
    }
    @Controller public static class ViewController {
        final IOException failure = new IOException("view failure");
        @RequestMapping("/view-error") public String run() throws IOException { throw failure; }
        @ExceptionHandler(IOException.class)
        public ModelAndView handle(IOException e, HttpServletResponse response) {
            response.setStatus(409);
            return new ModelAndView("errors/detail").addObject("message", e.getMessage());
        }
        @RequestMapping("/string-error") public String stringFailure() { throw new IllegalArgumentException(); }
        @ExceptionHandler(IllegalArgumentException.class)
        public String name() { return "errors/name"; }
    }
    @Controller public static class BindingController {
        int calls;
        @RequestMapping("/binding") public String run(@RequestParam("id") int id) { calls++; return "unused"; }
        @ExceptionHandler(RequestParameterException.class) @ResponseBody
        public Map<String, Object> handle(HttpServletResponse response) {
            response.setStatus(400); return Map.of("handled", true, "calls", calls);
        }
    }
    @Controller public static class UnhandledController {
        final IllegalStateException failure = new IllegalStateException("private detail");
        @RequestMapping(value="/unhandled", method=RequestMethod.GET)
        public String run() { throw failure; }
    }
    @Controller public static class FailingHandlerController {
        final RequestParameterException original = new RequestParameterException("original request error");
        final IllegalStateException secondary = new IllegalStateException("handler failure");
        int handled;
        @RequestMapping("/broken-handler") public String run() throws RequestParameterException { throw original; }
        @ExceptionHandler(RequestParameterException.class)
        public void handle() { handled++; throw secondary; }
    }
    @Controller public static class EmptyController {
        int nullCalls;
        int voidCalls;
        @RequestMapping("/null-error") public String nullFailure() { throw new IllegalArgumentException(); }
        @ExceptionHandler(IllegalArgumentException.class)
        public Object empty(HttpServletResponse response) { nullCalls++; response.setStatus(204); return null; }
        @RequestMapping("/void-error") public String voidFailure() { throw new IllegalStateException(); }
        @ExceptionHandler(IllegalStateException.class)
        public void completed(HttpServletResponse response) { voidCalls++; response.setStatus(204); }
    }
    @Controller @ResponseBody public static class ClassBodyController {
        @RequestMapping("/class-error") public String run() throws IOException { throw new IOException(); }
        @ExceptionHandler(IOException.class) public String handle() { return "class-body"; }
    }
    private static class InspectableServlet extends DispatcherServlet {
        ApplicationContext context;
        @Override protected void onRefresh(ApplicationContext context) throws ServletException {
            this.context = context; super.onRefresh(context);
        }
        // Exercise production resolver sorting with a deliberately reversed input order.
        @SuppressWarnings({"rawtypes", "unchecked"})
        void useResolvers(HandlerExceptionResolver... resolvers) throws ServletException {
            Map<String, HandlerExceptionResolver> ordered = new LinkedHashMap<>();
            for (int i = 0; i < resolvers.length; i++) ordered.put("resolver" + i, resolvers[i]);
            ApplicationContext view = (ApplicationContext) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{ApplicationContext.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("getBeansOfType")) throw new AssertionError(method.getName());
                    if (args[0] == HandlerExceptionResolver.class) return ordered;
                    return context.getBeansOfType((Class) args[0]);
                });
            super.onRefresh(view);
        }
    }
    private InspectableServlet servlet;
    private final List<String> events = new ArrayList<>();
    private final List<Exception> completions = new ArrayList<>();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Before public void start() throws Exception {
        servlet = new InspectableServlet();
        ServletConfig config = (ServletConfig) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{ServletConfig.class}, (proxy, method, args) -> switch (method.getName()) {
                case "getInitParameter" -> "contextConfigLocation".equals(args[0]) ? "classpath:mvc/exception-handler.xml" : null;
                case "getServletName" -> "exception-test";
                case "getServletContext" -> null;
                default -> throw new AssertionError(method.getName());
            });
        servlet.init(config);
        JsonController controller = bean(JsonController.class);
        controller.expected = controller;
        bean(RequestMappingHandlerMapping.class).setInterceptors(List.of(new HandlerInterceptor() {
            @Override public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler) {
                events.add("pre"); return true;
            }
            @Override public void postHandle(HttpServletRequest req, HttpServletResponse resp, Object handler, ModelAndView mv) {
                events.add("post");
            }
            @Override public void afterCompletion(HttpServletRequest req, HttpServletResponse resp, Object handler, Exception failure) {
                events.add("after"); completions.add(failure);
            }
        }));
    }
    @After public void stop() { if (servlet != null) servlet.destroy(); }
    private <T> T bean(Class<T> type) { return servlet.context.getBean(type); }
    private MockMvcExchange send(String path) throws Exception {
        MockMvcExchange exchange = new MockMvcExchange(path);
        servlet.service(exchange.request, exchange.response);
        return exchange;
    }

    @Test public void exactHandlerWritesJsonAndPreservesControllerExceptionAndRequestIdentity() throws Exception {
        MockMvcExchange exchange = send("/json");
        JsonController controller = bean(JsonController.class);
        assertEquals(422, exchange.status);
        assertEquals("application/json", exchange.contentType);
        assertEquals(JSON.readTree("{\"message\":\"数字错误\",\"sameInstance\":true}"), JSON.readTree(exchange.body()));
        assertEquals(1, controller.calls);
        assertEquals(1, controller.handled);
        assertSame(controller.failure, controller.seen);
        assertSame(exchange.request, controller.seenRequest);
        assertEquals(List.of("pre", "after"), events);
        assertEquals(List.of(controller.failure), completions);
        assertEquals(0, exchange.forwards);
    }
    @Test public void prototypeHandlerUsesTheInstanceThatFailedForEachRequest() throws Exception {
        MockMvcExchange first = send("/prototype");
        MockMvcExchange second = send("/prototype");
        assertEquals(1, JSON.readTree(first.body()).get("calls").asInt());
        assertEquals(1, JSON.readTree(second.body()).get("calls").asInt());
        var a = (InvocableHandlerMethod.ControllerInvocation) first.attributes.get(InvocableHandlerMethod.CONTROLLER_ATTRIBUTE);
        var b = (InvocableHandlerMethod.ControllerInvocation) second.attributes.get(InvocableHandlerMethod.CONTROLLER_ATTRIBUTE);
        assertNotSame(a.controller(), b.controller());
    }
    @Test public void errorModelIsExposedBeforeForwardingExactlyOnce() throws Exception {
        MockMvcExchange exchange = send("/view-error");
        assertEquals(409, exchange.status);
        assertEquals("/WEB-INF/views/errors/detail.jsp", exchange.forwardedPath);
        assertEquals("view failure", exchange.forwardedAttributes.get("message"));
        assertEquals(1, exchange.forwards);
        assertEquals("", exchange.body());
        assertEquals(List.of("pre", "after"), events);
        assertEquals(List.of(bean(ViewController.class).failure), completions);
    }
    @Test public void unannotatedStringHandlerReturnsAViewName() throws Exception {
        MockMvcExchange exchange = send("/string-error");
        assertEquals("/WEB-INF/views/errors/name.jsp", exchange.forwardedPath);
        assertEquals(1, exchange.forwards);
    }
    @Test public void classResponseBodyAppliesToExceptionMethod() throws Exception {
        MockMvcExchange exchange = send("/class-error");
        assertEquals("\"class-body\"", exchange.body());
        assertEquals("application/json", exchange.contentType);
        assertEquals(0, exchange.forwards);
    }
    @Test public void argumentFailureCanBeHandledBeforeControllerMethodRunsAndClearsStaleInstance() throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/binding");
        exchange.attributes.put(InvocableHandlerMethod.CONTROLLER_ATTRIBUTE, new Object());
        servlet.service(exchange.request, exchange.response);
        assertEquals(400, exchange.status);
        assertTrue(JSON.readTree(exchange.body()).get("handled").asBoolean());
        assertEquals(0, bean(BindingController.class).calls);
        assertNull(exchange.attributes.get(InvocableHandlerMethod.CONTROLLER_ATTRIBUTE));
        assertTrue(completions.getFirst() instanceof RequestParameterException);
    }
    @Test public void nullAndVoidHandlersFinishWithoutRenderingOrDefaultFallback() throws Exception {
        for (String path : List.of("/null-error", "/void-error")) {
            MockMvcExchange exchange = send(path);
            assertEquals(204, exchange.status);
            assertEquals("", exchange.body());
            assertEquals(0, exchange.forwards);
        }
        assertEquals(1, bean(EmptyController.class).nullCalls);
        assertEquals(1, bean(EmptyController.class).voidCalls);
    }
    @Test public void responseBufferIsClearedBeforeWritingTheError() throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/json");
        exchange.response.getWriter().write("partial success");
        servlet.service(exchange.request, exchange.response);
        assertFalse(exchange.body().contains("partial success"));
        assertEquals(1, exchange.resets);
        assertEquals("数字错误", JSON.readTree(exchange.body()).get("message").asString());
    }
    @Test public void localHandlerSortsBeforeDefaultEvenWhenDefaultIsListedFirst() throws Exception {
        servlet.useResolvers(bean(DefaultHandlerExceptionResolver.class), bean(ExceptionHandlerExceptionResolver.class));
        assertEquals(422, send("/json").status);
        assertEquals(1, bean(JsonController.class).handled);
    }
    @Test public void noLocalMatchFallsThroughToDefault500() throws Exception {
        MockMvcExchange exchange = send("/unhandled");
        assertEquals(500, exchange.status);
        assertEquals("Server Error", JSON.readTree(exchange.body()).get("message").asString());
        assertFalse(exchange.body().contains("private detail"));
        assertEquals(0, bean(JsonController.class).handled);
    }
    @Test public void missingPathFallsThroughToDefault404() throws Exception {
        MockMvcExchange exchange = send("/missing");
        assertEquals(404, exchange.status);
        assertEquals("/app/missing", JSON.readTree(exchange.body()).get("path").asString());
        assertTrue(events.isEmpty());
    }
    @Test public void methodMismatchFallsThroughToDefault405AndAllowHeader() throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/unhandled");
        exchange.httpMethod = "POST";
        servlet.service(exchange.request, exchange.response);
        assertEquals(405, exchange.status);
        assertEquals("GET, HEAD, OPTIONS", exchange.headers.get("Allow"));
        assertEquals(405, JSON.readTree(exchange.body()).get("status").asInt());
        assertTrue(events.isEmpty());
    }
    @Test public void failedHandlerPassesNewExceptionToDefaultAndRetainsOriginal() throws Exception {
        MockMvcExchange exchange = send("/broken-handler");
        FailingHandlerController controller = bean(FailingHandlerController.class);
        assertEquals(500, exchange.status); // Original is a 400; the handler failure is a 500.
        assertArrayEquals(new Throwable[]{controller.original}, controller.secondary.getSuppressed());
        assertEquals(1, controller.handled);
        assertEquals(List.of(controller.original), completions);
    }
    @Test public void unhandledSecondaryFailurePropagatesAndReachesCompletion() throws Exception {
        servlet.useResolvers(bean(ExceptionHandlerExceptionResolver.class));
        MockMvcExchange exchange = new MockMvcExchange("/broken-handler");
        ServletException failure = assertThrows(ServletException.class,
            () -> servlet.service(exchange.request, exchange.response));
        FailingHandlerController controller = bean(FailingHandlerController.class);
        assertSame(controller.secondary, failure.getCause());
        assertEquals(List.of(controller.secondary), completions);
        assertArrayEquals(new Throwable[]{controller.original}, controller.secondary.getSuppressed());
    }
    @Test public void committedResponseIsNotRewrittenAndExceptionPropagates() throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/json");
        exchange.response.getWriter().write("already sent");
        exchange.response.flushBuffer();
        ServletException failure = assertThrows(ServletException.class,
            () -> servlet.service(exchange.request, exchange.response));
        assertSame(bean(JsonController.class).failure, failure.getCause());
        assertEquals("already sent", exchange.body());
        assertEquals(0, exchange.resets);
        assertEquals(0, bean(JsonController.class).handled);
        assertEquals(List.of(bean(JsonController.class).failure), completions);
    }
    @Test public void duplicateExceptionDeclarationFailsActualXmlStartup() {
        BeansException failure = assertThrows(BeansException.class,
            () -> new ClassPathXmlApplicationContext("classpath:mvc/exception-handler-duplicate.xml"));
        StringBuilder messages = new StringBuilder();
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) messages.append(cause.getMessage());
        assertTrue(messages.toString(), messages.toString().contains("Ambiguous @ExceptionHandler"));
    }
}
