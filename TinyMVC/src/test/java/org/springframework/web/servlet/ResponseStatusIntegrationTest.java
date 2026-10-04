package org.springframework.web.servlet;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.Map;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.ControllerAdvice;
import org.springframework.web.annotations.*;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.Assert.*;

/** Real MVC startup and HTTP status application for normal, local and global handlers. */
public class ResponseStatusIntegrationTest {
    @Controller @ResponseStatus(202) public static class Routes {
        int calls;
        @RequestMapping("/created") @ResponseStatus(201) @ResponseBody
        public Map<String, Object> created() { calls++; return Map.of("created", true); }
        @RequestMapping("/accepted") @ResponseBody
        public String accepted() { calls++; return "accepted"; }
        @RequestMapping("/empty") @ResponseStatus(204)
        public void empty() { calls++; }
        @RequestMapping("/global-class") @ResponseStatus(201)
        public String ioFailure() throws IOException { calls++; throw new IOException("unavailable"); }
        @RequestMapping("/global-method") @ResponseStatus(201)
        public String argumentFailure() { calls++; throw new IllegalArgumentException("invalid"); }
    }
    @Controller @ResponseStatus(202) public static class Local {
        int handled;
        @RequestMapping("/local-status") @ResponseStatus(201)
        public String run() { throw new IllegalArgumentException("local"); }
        @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(409) @ResponseBody
        public String handle() { handled++; return "local"; }
    }
    @ControllerAdvice @ResponseStatus(503) @ResponseBody public static class Advice {
        int calls;
        @ExceptionHandler(IOException.class)
        public String io() { calls++; return "unavailable"; }
        @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(422)
        public String argument() { calls++; return "invalid"; }
    }
    @Controller public static class ViewController {
        @RequestMapping("/status-view") @ResponseStatus(203)
        public ModelAndView view() { return new ModelAndView("status/detail").addObject("name", "Alice"); }
    }
    private static class InspectableServlet extends DispatcherServlet {
        ApplicationContext context;
        @Override protected void onRefresh(ApplicationContext context) throws ServletException {
            this.context = context; super.onRefresh(context);
        }
    }
    private InspectableServlet servlet;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    @Before public void start() throws Exception {
        servlet = new InspectableServlet();
        ServletConfig config = (ServletConfig) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{ServletConfig.class}, (proxy, method, args) -> switch (method.getName()) {
                case "getInitParameter" -> "contextConfigLocation".equals(args[0]) ? "classpath:mvc/response-status.xml" : null;
                case "getServletName" -> "response-status-test";
                case "getServletContext" -> null;
                default -> throw new AssertionError(method.getName());
            });
        servlet.init(config);
    }
    @After public void stop() { if (servlet != null) servlet.destroy(); }
    private MockMvcExchange send(String path) throws Exception {
        MockMvcExchange exchange = new MockMvcExchange(path);
        servlet.service(exchange.request, exchange.response);
        return exchange;
    }
    private void assertJson(MockMvcExchange exchange, int status, String json) throws Exception {
        assertEquals(status, exchange.status);
        assertEquals("application/json", exchange.contentType);
        assertEquals(JSON.readTree(json), JSON.readTree(exchange.body()));
        assertEquals(0, exchange.forwards);
    }
    @Test public void normalMethodStatusOverridesClassAndWritesJson() throws Exception {
        assertJson(send("/created"), 201, "{\"created\":true}");
        assertEquals(1, servlet.context.getBean(Routes.class).calls);
    }
    @Test public void normalMethodUsesControllerClassStatus() throws Exception {
        assertJson(send("/accepted"), 202, "\"accepted\"");
        assertEquals(1, servlet.context.getBean(Routes.class).calls);
    }
    @Test public void voidMethodReturns204WithoutBodyOrView() throws Exception {
        MockMvcExchange exchange = send("/empty");
        assertEquals(204, exchange.status);
        assertEquals("", exchange.body());
        assertEquals(0, exchange.forwards);
        assertEquals(1, servlet.context.getBean(Routes.class).calls);
    }
    @Test public void localExceptionStatusReplacesNormalMethodStatus() throws Exception {
        assertJson(send("/local-status"), 409, "\"local\"");
        assertEquals(1, servlet.context.getBean(Local.class).handled);
        assertEquals(0, servlet.context.getBean(Advice.class).calls);
    }
    @Test public void globalExceptionUsesAdviceClassInsteadOfControllerStatus() throws Exception {
        assertJson(send("/global-class"), 503, "\"unavailable\"");
        assertEquals(1, servlet.context.getBean(Advice.class).calls);
    }
    @Test public void adviceMethodStatusOverridesAdviceClassStatus() throws Exception {
        assertJson(send("/global-method"), 422, "\"invalid\"");
        assertEquals(1, servlet.context.getBean(Advice.class).calls);
    }
    @Test public void viewIsRenderedWithDeclaredStatusAndModel() throws Exception {
        MockMvcExchange exchange = send("/status-view");
        assertEquals(203, exchange.status);
        assertEquals("/WEB-INF/views/status/detail.jsp", exchange.forwardedPath);
        assertEquals("Alice", exchange.forwardedAttributes.get("name"));
        assertEquals(1, exchange.forwards);
    }
}
