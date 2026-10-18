package org.springframework.example;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.factory.annotation.AutowiredAnnotationBeanPostProcessor;
import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.web.method.DefaultHandlerExceptionResolver;
import org.springframework.web.servlet.DispatcherServlet;

import static org.junit.Assert.*;

public class ExampleWebConfigurationTest {
    private ClassPathXmlApplicationContext context;
    private TestDispatcher dispatcher;

    @Before
    public void setUp() throws Exception {
        context = new ClassPathXmlApplicationContext(new String[]{
                "classpath:annotation-infrastructure.xml", "classpath:applicationContext.xml",
                "classpath:transaction-context.xml", "classpath:transaction-test-datasource.xml"});
        dispatcher = new TestDispatcher();
        dispatcher.initialize(context);
    }

    @After
    public void tearDown() {
        if (context != null) context.close();
    }

    @Test
    public void scanningReusesSharedAutowiredProcessor() {
        assertEquals(1, context.getBeansOfType(AutowiredAnnotationBeanPostProcessor.class).size());
        assertEquals(1, context.getBeansOfType(DefaultHandlerExceptionResolver.class).size());
    }

    @Test
    public void unmatchedPathReturnsJson404() throws Exception {
        Response response = new Response();
        dispatcher.dispatch(request("GET", "/v2/user/list"), response.proxy());
        assertEquals(404, response.status);
        assertEquals("application/json", response.contentType);
        assertTrue(response.body.toString(StandardCharsets.UTF_8).contains("/v2/user/list"));
    }

    @Test
    public void invalidPathVariableReturnsJson400BeforeDatabaseAccess() throws Exception {
        Response response = new Response();
        dispatcher.dispatch(request("DELETE", "/api/v2/user/not-an-integer"), response.proxy());
        assertEquals(400, response.status);
        assertEquals("application/json", response.contentType);
    }

    private static class TestDispatcher extends DispatcherServlet {
        void initialize(ClassPathXmlApplicationContext context) throws Exception { onRefresh(context); }
        void dispatch(HttpServletRequest request, HttpServletResponse response) throws Exception {
            doDispatcher(request, response);
        }
    }

    private static HttpServletRequest request(String method, String path) {
        java.util.Map<String, Object> attributes = new java.util.HashMap<>();
        return (HttpServletRequest) Proxy.newProxyInstance(HttpServletRequest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class}, (proxy, invoked, args) -> switch (invoked.getName()) {
                    case "getMethod" -> method;
                    case "getRequestURI" -> path;
                    case "getContextPath" -> "";
                    case "getAttribute" -> attributes.get((String) args[0]);
                    case "setAttribute" -> attributes.put((String) args[0], args[1]);
                    case "removeAttribute" -> attributes.remove((String) args[0]);
                    default -> throw new AssertionError("Unexpected request call: " + invoked.getName());
                });
    }

    private static class Response {
        int status = 200;
        String contentType;
        final ByteArrayOutputStream body = new ByteArrayOutputStream();
        HttpServletResponse proxy() {
            ServletOutputStream output = new ServletOutputStream() {
                public boolean isReady() { return true; }
                public void setWriteListener(WriteListener listener) {}
                public void write(int value) { body.write(value); }
            };
            return (HttpServletResponse) Proxy.newProxyInstance(HttpServletResponse.class.getClassLoader(),
                    new Class<?>[]{HttpServletResponse.class}, (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "isCommitted": return false;
                            case "resetBuffer": body.reset(); return null;
                            case "setStatus": status = (int) args[0]; return null;
                            case "setContentType": contentType = (String) args[0]; return null;
                            case "getOutputStream": return output;
                            default: throw new AssertionError("Unexpected response call: " + method.getName());
                        }
                    });
        }
    }
}
