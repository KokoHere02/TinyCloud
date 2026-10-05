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
import org.springframework.web.annotations.PathVariable;
import org.springframework.web.annotations.RequestMapping;
import org.springframework.web.annotations.RequestParam;
import org.springframework.web.annotations.ResponseBody;
import org.springframework.web.enums.RequestMethod;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.Assert.*;

/** Real XML startup and dispatch through mapping, adapter, conversion and JSON error handling. */
public class PathVariableBindingTest {
    @Controller @ResponseBody @RequestMapping("/users")
    public static class Users {
        int calls;
        @RequestMapping(value="/{id}", method=RequestMethod.GET)
        public Map<String, Object> find(@PathVariable("id") Long id,
                @RequestParam(value="detail", defaultValue="false") boolean detail) {
            calls++; return Map.of("id", id, "detail", detail);
        }
        @RequestMapping(value="/current", method=RequestMethod.GET)
        public String current() { calls++; return "current"; }
        @RequestMapping(value="/{name}", method=RequestMethod.POST)
        public String create(@PathVariable("name") String name) { calls++; return name; }
    }
    @Controller @ResponseBody @RequestMapping("/teams/{teamId}")
    public static class TeamUsers {
        int calls;
        @RequestMapping(value="/users/{userId}", method=RequestMethod.GET)
        public Map<String, Object> find(@PathVariable("userId") int user,
                @PathVariable("teamId") String team) {
            calls++; return Map.of("team", team, "user", user);
        }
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
                case "getInitParameter" -> "contextConfigLocation".equals(args[0]) ? "classpath:mvc/path-variable.xml" : null;
                case "getServletName" -> "path-variable-test";
                case "getServletContext" -> null;
                default -> throw new AssertionError(method.getName());
            });
        servlet.init(config);
    }
    @After public void stop() { if (servlet != null) servlet.destroy(); }
    private Users users() { return servlet.context.getBean(Users.class); }
    private MockMvcExchange send(String path, String method, Map<String, String> query) throws Exception {
        MockMvcExchange exchange = new MockMvcExchange(path);
        exchange.httpMethod = method;
        exchange.parameters.putAll(query);
        servlet.service(exchange.request, exchange.response);
        return exchange;
    }
    private MockMvcExchange get(String path) throws Exception { return send(path, "GET", Map.of()); }
    private void assertJson(MockMvcExchange exchange, String json) throws Exception {
        assertEquals(200, exchange.status);
        assertEquals("application/json", exchange.contentType);
        assertEquals(JSON.readTree(json), JSON.readTree(exchange.body()));
        assertEquals(0, exchange.forwards);
    }

    @Test public void bindsPathAndQueryTogetherWithoutQueryOverridingPath() throws Exception {
        MockMvcExchange exchange = send("/users/123", "GET", Map.of("id", "999", "detail", "true"));
        assertJson(exchange, "{\"id\":123,\"detail\":true}");
        assertEquals(Map.of("id", "123"), exchange.attributes.get(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE));
        assertEquals(1, users().calls);
    }
    @Test public void classAndMethodVariablesBindByNameInParameterDeclarationOrder() throws Exception {
        assertJson(get("/teams/engineering/users/42"), "{\"team\":\"engineering\",\"user\":42}");
        assertEquals(1, servlet.context.getBean(TeamUsers.class).calls);
        assertEquals(0, users().calls);
    }
    @Test public void exactPathWinsInsteadOfConvertingCurrentToLong() throws Exception {
        MockMvcExchange exchange = get("/users/current");
        assertJson(exchange, "\"current\"");
        assertEquals(Map.of(), exchange.attributes.get(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE));
        assertEquals(1, users().calls);
    }
    @Test public void sameTemplateShapeForAnotherHttpMethodUsesItsOwnVariableName() throws Exception {
        MockMvcExchange exchange = send("/users/alice", "POST", Map.of());
        assertJson(exchange, "\"alice\"");
        assertEquals(Map.of("name", "alice"), exchange.attributes.get(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE));
        assertEquals(1, users().calls);
    }
    @Test public void malformedAndOverflowingNumbersReturn400BeforeControllerInvocation() throws Exception {
        for (String value : new String[]{"abc", "9223372036854775808"}) {
            MockMvcExchange exchange = get("/users/" + value);
            assertEquals(400, exchange.status);
            var error = JSON.readTree(exchange.body());
            assertEquals(400, error.get("status").asInt());
            assertEquals("/app/users/" + value, error.get("path").asString());
            assertTrue(error.get("message").asString().contains("id"));
        }
        assertEquals(0, users().calls);
    }
    @Test public void emptyExtraAndTrailingSegmentsReturn404() throws Exception {
        for (String path : new String[]{"/missing", "/users/", "/users/12/extra", "/users/12/", "/teams//users/1"}) {
            MockMvcExchange exchange = get(path);
            assertEquals(path, 404, exchange.status);
            assertEquals(404, JSON.readTree(exchange.body()).get("status").asInt());
            assertEquals("/app" + path, JSON.readTree(exchange.body()).get("path").asString());
        }
        assertEquals(0, users().calls);
        assertEquals(0, servlet.context.getBean(TeamUsers.class).calls);
    }
    @Test public void matchedPathWithWrongMethodReturns405AndCombinedAllow() throws Exception {
        MockMvcExchange exchange = send("/users/123", "DELETE", Map.of());
        assertEquals(405, exchange.status);
        assertEquals("GET, HEAD, POST, OPTIONS", exchange.headers.get("Allow"));
        assertEquals(405, JSON.readTree(exchange.body()).get("status").asInt());
        assertEquals(0, users().calls);
    }
    @Test public void separateRequestsKeepIndependentPathVariables() throws Exception {
        MockMvcExchange first = get("/users/1");
        MockMvcExchange second = get("/users/2");
        assertJson(first, "{\"id\":1,\"detail\":false}");
        assertJson(second, "{\"id\":2,\"detail\":false}");
        assertEquals(Map.of("id", "1"), first.attributes.get(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE));
        assertEquals(Map.of("id", "2"), second.attributes.get(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE));
        assertEquals(2, users().calls);
    }
    @Test public void decodesUtf8PathVariableBeforeStoringAndBindingIt() throws Exception {
        MockMvcExchange exchange = send("/users/%E5%BC%A0%E4%B8%89", "POST", Map.of("name", "query"));
        assertJson(exchange, "\"张三\"");
        assertEquals(Map.of("name", "张三"), exchange.attributes.get(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE));
        assertEquals(1, users().calls);
    }
    @Test public void preservesPlusAndDecodesSpaceInPathVariables() throws Exception {
        assertJson(send("/users/a+b", "POST", Map.of()), "\"a+b\"");
        assertJson(send("/users/a%2Bb", "POST", Map.of()), "\"a+b\"");
        assertJson(send("/users/hello%20world", "POST", Map.of()), "\"hello world\"");
        assertEquals(3, users().calls);
    }
    @Test public void encodedSlashMatchesOneSegmentAndIsDecodedOnlyOnce() throws Exception {
        // These URIs have already reached the servlet; container rejection is outside this test.
        assertJson(send("/users/a%2Fb", "POST", Map.of()), "\"a/b\"");
        assertJson(send("/users/%252F", "POST", Map.of()), "\"%2F\"");
        assertEquals(404, send("/users/a/b", "POST", Map.of()).status);
        assertEquals(2, users().calls);
    }
    @Test public void decodesBeforeNumericConversion() throws Exception {
        MockMvcExchange exchange = get("/users/%31%32%33");
        assertJson(exchange, "{\"id\":123,\"detail\":false}");
        assertEquals(Map.of("id", "123"), exchange.attributes.get(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE));
        assertEquals(1, users().calls);
    }
    @Test public void invalidEncodingReturnsJson400WithoutInvokingController() throws Exception {
        for (String value : new String[]{"%", "%2", "%GG", "a%", "%41%", "%C3%28", "%E5%BC", "%FF"}) {
            MockMvcExchange exchange = send("/users/" + value, "POST", Map.of());
            assertEquals(value, 400, exchange.status);
            assertEquals("application/json", exchange.contentType);
            var error = JSON.readTree(exchange.body());
            assertEquals(400, error.get("status").asInt());
            assertEquals("/app/users/" + value, error.get("path").asString());
            assertTrue(error.get("message").asString().contains("name"));
            assertEquals(0, exchange.forwards);
            assertEquals(0, users().calls);
        }
    }
    @Test public void exactRouteReplacesStaleVariablesWithAnEmptyMap() throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/users/current");
        exchange.attributes.put(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("id", "stale"));
        servlet.service(exchange.request, exchange.response);
        assertEquals(Map.of(), exchange.attributes.get(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE));
        assertJson(exchange, "\"current\"");
    }
}
