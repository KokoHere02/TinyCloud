package org.springframework.web.servlet;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Proxy;
import java.util.Collections;

import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.Test;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.web.servlet.handler.BeanNameUrlHandlerMapping;
import org.springframework.web.servlet.mvc.Controller;
import org.springframework.web.servlet.mvc.SimpleControllerHandlerAdapter;

import static org.junit.Assert.*;

/** Uses the public Servlet lifecycle and real TinySpring XML initialization. */
public class DispatcherServletTest {
    public static class GreetingService implements DisposableBean {
        private int calls;
        private boolean destroyed;
        public String greet() { calls++; return "Hello TinyMVC"; }
        @Override public void destroy() { destroyed = true; }
    }

    public static class HelloController implements Controller {
        private GreetingService greetingService;
        public void setGreetingService(GreetingService service) { this.greetingService = service; }
        @Override
        public ModelAndView handleRequest(HttpServletRequest request, HttpServletResponse response)
                throws IOException {
            response.setContentType("text/plain;charset=UTF-8");
            response.getWriter().write(greetingService.greet());
            return null;
        }
    }

    public static class FailureController implements Controller {
        final IllegalStateException failure = new IllegalStateException("controller failed");
        @Override
        public ModelAndView handleRequest(HttpServletRequest request, HttpServletResponse response) {
            throw failure;
        }
    }

    private static class InspectableServlet extends DispatcherServlet {
        ApplicationContext context;
        GreetingService service;
        InspectableServlet() {}
        InspectableServlet(ConfigurableApplicationContext context) { super(context); }
        @Override
        protected void onRefresh(ApplicationContext context) throws ServletException {
            this.context = context;
            service = context.getBean("greetingService", GreetingService.class);
            super.onRefresh(context);
        }
        GreetingService greeting() { return context.getBean("greetingService", GreetingService.class); }
    }

    @Test
    public void initializationRetainsServletConfigAndGetUsesInjectedController() throws Exception {
        InspectableServlet servlet = new InspectableServlet();
        ServletConfig config = config("classpath:mvc/dispatcher.xml");
        try {
            servlet.init(config);
            assertSame(config, servlet.getServletConfig());
            Response response = new Response();
            servlet.service(request("GET", "/hello", ""), response.proxy());
            assertEquals(200, response.status);
            assertEquals("Hello TinyMVC", response.body.toString());
            assertEquals("text/plain;charset=UTF-8", response.contentType);
            assertEquals(1, servlet.greeting().calls);
        } finally {
            servlet.destroy();
        }
    }

    @Test
    public void postAndContextPathReachSameController() throws Exception {
        InspectableServlet servlet = initialized();
        try {
            Response response = new Response();
            servlet.service(request("POST", "/app/hello", "/app"), response.proxy());
            assertEquals(200, response.status);
            assertEquals("Hello TinyMVC", response.body.toString());
            assertEquals(1, servlet.greeting().calls);
        } finally {
            servlet.destroy();
        }
    }

    @Test
    public void unknownPathWithoutResolverPropagatesWithoutCallingController() throws Exception {
        InspectableServlet servlet = initialized();
        try {
            Response response = new Response();
            ServletException failure = assertThrows(ServletException.class,
                () -> servlet.service(request("GET", "/missing", ""), response.proxy()));
            assertTrue(failure.getCause() instanceof org.springframework.web.bind.NoHandlerFoundException);
            assertEquals("", response.body.toString());
            assertEquals(0, servlet.greeting().calls);
        } finally {
            servlet.destroy();
        }
    }

    @Test
    public void controllerExceptionIsPreservedAsServletExceptionCause() throws Exception {
        InspectableServlet servlet = initialized();
        try {
            FailureController controller = servlet.context.getBean("/failure", FailureController.class);
            ServletException error = assertThrows(ServletException.class,
                () -> servlet.service(request("GET", "/failure", ""), new Response().proxy()));
            assertSame(controller.failure, error.getCause());
        } finally {
            servlet.destroy();
        }
    }

    @Test
    public void unsupportedHandlerReportsMissingAdapter() throws Exception {
        InspectableServlet servlet = initialized();
        try {
            ServletException error = assertThrows(ServletException.class,
                () -> servlet.service(request("GET", "/unsupported", ""), new Response().proxy()));
            assertTrue(error.getMessage().contains("No HandlerAdapter"));
        } finally {
            servlet.destroy();
        }
    }

    @Test
    public void destroyClosesOwnedApplicationContext() throws Exception {
        InspectableServlet servlet = initialized();
        GreetingService service = servlet.greeting();
        assertFalse(service.destroyed);
        servlet.destroy();
        assertTrue(service.destroyed);
    }

    @Test
    public void externalContextIsSharedAndRemainsOpenAfterServletDestruction() throws Exception {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(
            JavaWebConfig.class, JavaServiceConfig.class);
        InspectableServlet servlet = new InspectableServlet(context);
        GreetingService service = context.getBean(GreetingService.class);
        try {
            servlet.init(config(null));
            assertSame(context, servlet.context);
            Response response = new Response();
            servlet.service(request("GET", "/hello", ""), response.proxy());
            assertEquals("Hello TinyMVC", response.body.toString());
            assertEquals(1, service.calls);
            servlet.destroy();
            assertFalse(service.destroyed);
            assertSame(service, context.getBean(GreetingService.class));
        } finally {
            context.close();
        }
        assertTrue(service.destroyed);
    }

    @Test
    public void failedServletInitializationDoesNotCloseExternalContext() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(JavaServiceConfig.class);
        GreetingService service = context.getBean(GreetingService.class);
        InspectableServlet servlet = new InspectableServlet(context);
        try {
            assertThrows(ServletException.class, () -> servlet.init(config(null)));
            servlet.destroy();
            assertFalse(service.destroyed);
        } finally {
            context.close();
        }
        assertTrue(service.destroyed);
    }

    @Test
    public void missingOrBlankConfigLocationFailsClearly() {
        for (String location : new String[] {null, "   "}) {
            DispatcherServlet servlet = new DispatcherServlet();
            ServletException error = assertThrows(ServletException.class, () -> servlet.init(config(location)));
            assertTrue(error.getMessage().contains("Configure exactly one"));
        }
    }

    @Test
    public void javaConfigurationStartsMvcHandlesRequestAndClosesBeans() throws Exception {
        InspectableServlet servlet = new InspectableServlet();
        try {
            servlet.init(config(null, " " + JavaWebConfig.class.getName() + ", "
                    + JavaServiceConfig.class.getName() + " "));
            assertTrue(servlet.context instanceof AnnotationConfigApplicationContext);
            Response response = new Response();
            servlet.service(request("GET", "/hello", ""), response.proxy());
            assertEquals("Hello TinyMVC", response.body.toString());
            assertEquals(1, servlet.greeting().calls);
            assertFalse(servlet.service.destroyed);
        } finally {
            servlet.destroy();
        }
        assertTrue(servlet.service.destroyed);
    }

    @Test
    public void bothConfigurationModesAreRejected() {
        ServletException error = assertThrows(ServletException.class, () ->
                new DispatcherServlet().init(config("classpath:mvc/dispatcher.xml", JavaWebConfig.class.getName())));
        assertTrue(error.getMessage().contains("Configure exactly one"));
    }

    @Test
    public void commaOnlyConfigurationReportsTheSelectedParameter() {
        for (String parameter : new String[]{"contextConfigLocation", "contextConfigClasses"}) {
            ServletConfig config = parameter.equals("contextConfigLocation")
                    ? config(" , , ", null) : config(null, " , , ");
            ServletException error = assertThrows(ServletException.class, () -> new DispatcherServlet().init(config));
            assertEquals("Missing " + parameter, error.getMessage());
        }
    }

    @Test
    public void missingConfigurationClassPreservesClassLoadingFailure() {
        ServletException error = assertThrows(ServletException.class, () ->
                new DispatcherServlet().init(config(null, "missing.Configuration")));
        assertTrue(error.getCause() instanceof ClassNotFoundException);
        assertTrue(error.getCause().getMessage().contains("missing.Configuration"));
    }

    @Test
    public void failedJavaMvcInitializationClosesCreatedContext() {
        InspectableServlet servlet = new InspectableServlet();
        ServletException error = assertThrows(ServletException.class, () ->
                servlet.init(config(null, JavaServiceConfig.class.getName())));
        assertTrue(error.getCause().getMessage().contains("HandlerMapping and HandlerAdapter"));
        assertTrue(servlet.service.destroyed);
    }

    @Configuration
    public static class JavaWebConfig {
        @Bean public BeanNameUrlHandlerMapping handlerMapping() { return new BeanNameUrlHandlerMapping(); }
        @Bean public SimpleControllerHandlerAdapter handlerAdapter() { return new SimpleControllerHandlerAdapter(); }
        @Bean("/hello") public HelloController helloController(GreetingService greetingService) {
            HelloController controller = new HelloController();
            controller.setGreetingService(greetingService);
            return controller;
        }
    }

    @Configuration
    public static class JavaServiceConfig {
        @Bean public GreetingService greetingService() { return new GreetingService(); }
    }

    @Test
    public void missingAdapterFailsInitializationAndClosesCreatedContext() {
        InspectableServlet servlet = new InspectableServlet();
        ServletException error = assertThrows(ServletException.class,
            () -> servlet.init(config("classpath:mvc/missing-adapter.xml")));
        assertNotNull(error.getCause());
        assertTrue(error.getCause().getMessage().contains("HandlerMapping and HandlerAdapter"));
        assertTrue(servlet.context != null);
        assertTrue(servlet.service.destroyed);
    }

    private static InspectableServlet initialized() throws ServletException {
        InspectableServlet servlet = new InspectableServlet();
        servlet.init(config("classpath:mvc/dispatcher.xml"));
        return servlet;
    }

    private static ServletConfig config(String location) {
        return config(location, null);
    }

    private static ServletConfig config(String location, String classes) {
        java.util.Map<String, String> parameters = new java.util.HashMap<>();
        if (location != null) parameters.put("contextConfigLocation", location);
        if (classes != null) parameters.put("contextConfigClasses", classes);
        return new ServletConfig() {
            @Override public String getServletName() { return "dispatcher"; }
            @Override public ServletContext getServletContext() { return null; }
            @Override public String getInitParameter(String name) {
                return parameters.get(name);
            }
            @Override public java.util.Enumeration<String> getInitParameterNames() {
                return Collections.enumeration(parameters.keySet());
            }
        };
    }

    private static HttpServletRequest request(String method, String uri, String contextPath) {
        return (HttpServletRequest) Proxy.newProxyInstance(HttpServletRequest.class.getClassLoader(),
            new Class<?>[] {HttpServletRequest.class}, (proxy, invoked, args) -> switch (invoked.getName()) {
                case "getMethod" -> method;
                case "getRequestURI" -> uri;
                case "getContextPath" -> contextPath;
                case "getProtocol" -> "HTTP/1.1";
                case "getDispatcherType" -> jakarta.servlet.DispatcherType.REQUEST;
                default -> throw new AssertionError("Unexpected request call: " + invoked.getName());
            });
    }

    private static class Response {
        final StringWriter body = new StringWriter();
        int status = 200;
        String contentType;
        HttpServletResponse proxy() {
            return (HttpServletResponse) Proxy.newProxyInstance(HttpServletResponse.class.getClassLoader(),
                new Class<?>[] {HttpServletResponse.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getWriter": return new PrintWriter(body);
                        case "setContentType": contentType = (String) args[0]; return null;
                        case "sendError": case "setStatus": status = (Integer) args[0]; return null;
                        case "containsHeader": return false;
                        default: throw new AssertionError("Unexpected response call: " + method.getName());
                    }
                });
        }
    }
}
