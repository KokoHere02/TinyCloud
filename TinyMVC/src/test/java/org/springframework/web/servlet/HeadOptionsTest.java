package org.springframework.web.servlet;

import java.lang.reflect.Proxy;
import java.util.Map;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Controller;
import org.springframework.web.annotations.*;
import org.springframework.web.enums.RequestMethod;
import org.springframework.web.servlet.view.View;
import org.springframework.web.servlet.view.ViewResolver;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.Assert.*;

/** Exercises XML registration and the public Servlet entry point. */
public class HeadOptionsTest {
    @Controller
    public static class Routes {
        int calls;
        @RequestMapping(value="/json", method=RequestMethod.GET)
        @ResponseBody @ResponseStatus(201)
        public Map<String, String> json() { calls++; return Map.of("message", "hello"); }

        @RequestMapping(value="/users/{id}", method=RequestMethod.GET)
        @ResponseBody
        public String user(@PathVariable("id") String id) { calls++; return "get:" + id; }

        @RequestMapping(value="/explicit/{id}", method=RequestMethod.GET)
        @ResponseBody @ResponseStatus(201)
        public String explicitGet(@PathVariable("id") String id) { calls++; return "get:" + id; }

        @RequestMapping(value="/explicit/{name}", method=RequestMethod.HEAD)
        @ResponseBody @ResponseStatus(202)
        public String explicitHead(@PathVariable("name") String name) { calls++; return "head:" + name; }

        @RequestMapping(value="/custom", method=RequestMethod.GET)
        @ResponseBody
        public String customGet() { calls++; return "get"; }

        @RequestMapping(value="/custom", method=RequestMethod.OPTIONS)
        @ResponseBody @ResponseStatus(202)
        public String customOptions() { calls++; return "custom-options"; }

        @RequestMapping(value="/post-only", method=RequestMethod.POST)
        @ResponseBody
        public String post() { calls++; return "posted"; }

        @RequestMapping(value="/head-only", method=RequestMethod.HEAD)
        @ResponseBody
        public String headOnly() { calls++; return "head-only"; }

        @RequestMapping("/unrestricted") @ResponseBody
        public String unrestricted() { calls++; return "unrestricted"; }

        @RequestMapping(value="/view", method=RequestMethod.GET)
        @ResponseStatus(203)
        public ModelAndView view() { calls++; return new ModelAndView("sample").addObject("message", "hello-view"); }

        @RequestMapping(value="/error", method=RequestMethod.GET)
        @ResponseBody
        public String error() { calls++; throw new IllegalStateException("test failure"); }
    }

    public static class TestViewResolver implements ViewResolver {
        @Override public View resolveViewName(String name) {
            if (!"sample".equals(name)) return null;
            return (model, request, response) -> {
                response.setContentType("text/plain;charset=UTF-8");
                response.setHeader("X-Request-Method", request.getMethod());
                response.getWriter().write(model.get("message").toString());
            };
        }
    }

    private static class InspectableServlet extends DispatcherServlet {
        ApplicationContext context;
        @Override protected void onRefresh(ApplicationContext context) throws ServletException {
            this.context = context;
            super.onRefresh(context);
        }
    }
    private InspectableServlet servlet;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Before public void start() throws Exception {
        servlet = new InspectableServlet();
        ServletConfig config = (ServletConfig) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{ServletConfig.class}, (proxy, method, args) -> switch (method.getName()) {
                case "getInitParameter" -> "contextConfigLocation".equals(args[0]) ? "classpath:mvc/head-options.xml" : null;
                case "getServletName" -> "head-options-test";
                case "getServletContext" -> null;
                default -> throw new AssertionError(method.getName());
            });
        servlet.init(config);
    }
    @After public void stop() { if (servlet != null) servlet.destroy(); }
    private Routes routes() { return servlet.context.getBean(Routes.class); }
    private MockMvcExchange send(String method, String path) throws Exception {
        MockMvcExchange exchange = new MockMvcExchange(path);
        exchange.httpMethod = method;
        servlet.service(exchange.request, exchange.response);
        return exchange;
    }

    @Test public void headFallsBackToGetAndBindsPathVariables() throws Exception {
        MockMvcExchange exchange = send("HEAD", "/users/alice");
        assertEquals(200, exchange.status);
        assertEquals(Map.of("id", "alice"), exchange.attributes.get(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE));
        // The mock records application writes; only the container suppresses wire bytes.
        assertEquals("get:alice", JSON.readTree(exchange.body()).asString());
        assertEquals(1, routes().calls);
    }

    @Test public void explicitHeadWinsOverGetWithDifferentTemplateVariableName() throws Exception {
        MockMvcExchange exchange = send("HEAD", "/explicit/alice");
        assertEquals(202, exchange.status);
        assertEquals(Map.of("name", "alice"), exchange.attributes.get(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE));
        assertEquals("head:alice", JSON.readTree(exchange.body()).asString());
        assertEquals(1, routes().calls);
    }

    @Test public void automaticOptionsDoesNotInvokeControllerAndMatches405Allow() throws Exception {
        MockMvcExchange options = send("OPTIONS", "/users/alice");
        assertEquals(200, options.status);
        assertEquals("GET, HEAD, OPTIONS", options.headers.get("Allow"));
        assertEquals("", options.body());
        assertEquals(0, options.forwards);
        MockMvcExchange rejected = send("POST", "/users/alice");
        assertEquals(405, rejected.status);
        assertEquals(options.headers.get("Allow"), rejected.headers.get("Allow"));
        assertEquals(405, JSON.readTree(rejected.body()).get("status").asInt());
        assertEquals(0, routes().calls);
    }

    @Test public void explicitOptionsRunsController() throws Exception {
        MockMvcExchange exchange = send("OPTIONS", "/custom");
        assertEquals(202, exchange.status);
        assertEquals("custom-options", JSON.readTree(exchange.body()).asString());
        assertEquals(1, routes().calls);
    }

    @Test public void postOnlyDoesNotGainGetOrHead() throws Exception {
        MockMvcExchange options = send("OPTIONS", "/post-only");
        assertEquals(200, options.status);
        assertEquals("POST, OPTIONS", options.headers.get("Allow"));
        MockMvcExchange head = send("HEAD", "/post-only");
        assertEquals(405, head.status);
        assertEquals("POST, OPTIONS", head.headers.get("Allow"));
        assertEquals(0, routes().calls);
    }

    @Test public void headOnlyDoesNotImplyGet() throws Exception {
        assertEquals("HEAD, OPTIONS", send("OPTIONS", "/head-only").headers.get("Allow"));
        MockMvcExchange get = send("GET", "/head-only");
        assertEquals(405, get.status);
        assertEquals("HEAD, OPTIONS", get.headers.get("Allow"));
        assertEquals(0, routes().calls);
    }

    @Test public void missingPathIs404ForHeadAndOptions() throws Exception {
        for (String method : new String[]{"HEAD", "OPTIONS"}) {
            MockMvcExchange exchange = send(method, "/missing");
            assertEquals(404, exchange.status);
            assertNull(exchange.headers.get("Allow"));
        }
        assertEquals(0, routes().calls);
    }

    @Test public void unrestrictedMappingHandlesOptionsAndHeadItself() throws Exception {
        for (String method : new String[]{"HEAD", "OPTIONS"}) {
            MockMvcExchange exchange = send(method, "/unrestricted");
            assertEquals(200, exchange.status);
            assertEquals("unrestricted", JSON.readTree(exchange.body()).asString());
        }
        assertEquals(2, routes().calls);
    }
}
