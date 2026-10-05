package org.springframework.web.servlet;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Controller;
import org.springframework.web.annotations.RequestMapping;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;

import static org.junit.Assert.*;

public class RequestMappingHandlerAdapterTest {
    @Controller
    @RequestMapping("/users")
    public static class TestController {
        int calls;
        final ModelAndView view = new ModelAndView("user/detail").addObject("username", "Alice");
        final IOException checked = new IOException("checked failure");
        final IllegalStateException runtime = new IllegalStateException("runtime failure");
        final AssertionError error = new AssertionError("controller error");

        @RequestMapping("/detail") public ModelAndView model() { calls++; return view; }
        public String name() { calls++; return "user/detail"; }
        public ModelAndView empty() { calls++; return null; }
        public void completed() { calls++; }
        public int unsupported() { calls++; return 42; }
        public String parameter(String value) { calls++; return value; }
        public String checkedFailure() throws IOException { calls++; throw checked; }
        public String runtimeFailure() { calls++; throw runtime; }
        public String errorFailure() { calls++; throw error; }
        public ModelAndView identity() { calls++; return new ModelAndView("identity").addObject("instance", this); }
    }

    private DefaultListableBeanFactory factory;
    private RequestMappingHandlerAdapter adapter;

    @Before public void setUp() {
        factory = new DefaultListableBeanFactory();
        factory.registerBeanDefinition("controller", new BeanDefinition(TestController.class));
        adapter = new RequestMappingHandlerAdapter();
        adapter.setBeanFactory(factory);
    }

    private HandlerMethod method(String name, Class<?>... parameters) throws Exception {
        return new HandlerMethod("controller", TestController.class.getMethod(name, parameters));
    }

    private ModelAndView invokeHandler(Object handler) throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/adapter");
        return adapter.handle(exchange.request, exchange.response, handler);
    }

    private TestController controller() { return factory.getBean("controller", TestController.class); }

    @Test public void supportsOnlyHandlerMethod() throws Exception {
        assertTrue(adapter.supports(method("model")));
        assertFalse(adapter.supports(controller()));
        assertFalse(adapter.supports(new Object()));
        assertFalse(adapter.supports(null));
    }

    @Test public void unsupportedHandlerFailsClearly() {
        ServletException failure = assertThrows(ServletException.class,
            () -> invokeHandler("invalid"));
        assertTrue(failure.getMessage().contains("Unsupported handler"));
    }

    @Test public void modelAndViewIsReturnedUnchangedAndInvokedExactlyOnce() throws Exception {
        TestController controller = controller();
        ModelAndView result = invokeHandler(method("model"));
        assertSame(controller.view, result);
        assertEquals("Alice", result.getModel().get("username"));
        assertEquals(1, controller.calls);
    }

    @Test public void stringBecomesLogicalViewName() throws Exception {
        ModelAndView result = invokeHandler(method("name"));
        assertEquals("user/detail", result.getViewName());
        assertTrue(result.getModel().isEmpty());
        assertEquals(1, controller().calls);
    }

    @Test public void nullResultSkipsRendering() throws Exception {
        assertNull(invokeHandler(method("empty")));
        assertEquals(1, controller().calls);
    }

    @Test public void voidResultSkipsRendering() throws Exception {
        assertNull(invokeHandler(method("completed")));
        assertEquals(1, controller().calls);
    }

    @Test public void parametersWithoutResolverAreRejectedBeforeBeanLookupOrMethodExecution() throws Exception {
        // This bean does not exist: argument validation must happen before bean lookup.
        HandlerMethod handler = new HandlerMethod("absent", TestController.class.getMethod("parameter", String.class));
        ServletException failure = assertThrows(ServletException.class, () -> invokeHandler(handler));
        assertTrue(failure.getMessage().contains("No argument resolver"));
        assertTrue(failure.getMessage().contains("parameter"));
        assertEquals(0, controller().calls);
    }

    @Test public void unsupportedReturnTypeReportsMethodAndActualType() throws Exception {
        ServletException failure = assertThrows(ServletException.class,
            () -> invokeHandler(method("unsupported")));
        assertTrue(failure.getMessage().contains("java.lang.Integer"));
        assertTrue(failure.getMessage().contains("unsupported()"));
        assertEquals(1, controller().calls);
    }

    @Test public void checkedExceptionIsUnwrappedWithoutLosingIdentity() throws Exception {
        assertSame(controller().checked, assertThrows(IOException.class,
            () -> invokeHandler(method("checkedFailure"))));
        assertEquals(1, controller().calls);
    }

    @Test public void runtimeExceptionIsUnwrappedWithoutLosingIdentity() throws Exception {
        assertSame(controller().runtime, assertThrows(IllegalStateException.class,
            () -> invokeHandler(method("runtimeFailure"))));
        assertEquals(1, controller().calls);
    }

    @Test public void errorIsUnwrappedWithoutLosingIdentity() throws Exception {
        assertSame(controller().error, assertThrows(AssertionError.class,
            () -> invokeHandler(method("errorFailure"))));
        assertEquals(1, controller().calls);
    }

    @Test public void prototypeControllerIsObtainedFromFactoryForEveryInvocation() throws Exception {
        factory.getBeanDefinition("controller").setScope(BeanDefinition.SCOPE_PROTOTYPE);
        HandlerMethod handler = method("identity");
        TestController first = (TestController) invokeHandler(handler).getModel().get("instance");
        TestController second = (TestController) invokeHandler(handler).getModel().get("instance");
        assertNotSame(first, second);
        assertEquals(1, first.calls);
        assertEquals(1, second.calls);
    }

    private static class InspectableServlet extends DispatcherServlet {
        ApplicationContext context;
        @Override protected void onRefresh(ApplicationContext context) throws ServletException {
            this.context = context;
            super.onRefresh(context);
        }
    }

    @Test public void servletLifecycleDispatchesAnnotatedMethodAndForwardsItsModel() throws Exception {
        InspectableServlet servlet = new InspectableServlet();
        Map<String, Object> attributes = new LinkedHashMap<>();
        String[] forwardedPath = {null};
        int[] forwards = {0};
        HttpServletResponse response = (HttpServletResponse) Proxy.newProxyInstance(
            HttpServletResponse.class.getClassLoader(), new Class<?>[] {HttpServletResponse.class},
            (proxy, method, args) -> {
                if (method.getName().equals("containsHeader") || method.getName().equals("isCommitted")) return false;
                throw new AssertionError("Unexpected response call: " + method.getName());
            });
        HttpServletRequest request = (HttpServletRequest) Proxy.newProxyInstance(
            HttpServletRequest.class.getClassLoader(), new Class<?>[] {HttpServletRequest.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getMethod": return "GET";
                    case "getRequestURI": return "/app/users/detail";
                    case "getContextPath": return "/app";
                    case "setAttribute": attributes.put((String) args[0], args[1]); return null;
                    case "removeAttribute": attributes.remove(args[0]); return null;
                    case "getRequestDispatcher":
                        forwardedPath[0] = (String) args[0];
                        return new RequestDispatcher() {
                            @Override public void forward(ServletRequest req, ServletResponse resp) {
                                assertSame(proxy, req);
                                assertSame(response, resp);
                                assertEquals("Alice", attributes.get("username"));
                                forwards[0]++;
                            }
                            @Override public void include(ServletRequest req, ServletResponse resp) {
                                fail("Expected forward");
                            }
                        };
                    default: throw new AssertionError("Unexpected request call: " + method.getName());
                }
            });
        ServletConfig config = (ServletConfig) Proxy.newProxyInstance(ServletConfig.class.getClassLoader(),
            new Class<?>[] {ServletConfig.class}, (proxy, method, args) -> switch (method.getName()) {
                case "getInitParameter" -> "contextConfigLocation".equals(args[0]) ? "classpath:mvc/request-adapter.xml" : null;
                case "getServletName" -> "dispatcher";
                case "getServletContext" -> null;
                default -> throw new AssertionError("Unexpected config call: " + method.getName());
            });
        try {
            servlet.init(config);
            servlet.service(request, response);
            assertEquals("/WEB-INF/views/user/detail.jsp", forwardedPath[0]);
            assertEquals(1, forwards[0]);
            assertEquals(1, servlet.context.getBean("controller", TestController.class).calls);
        } finally { servlet.destroy(); }
    }
}
