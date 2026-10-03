package org.springframework.web.servlet;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.web.HandlerInterceptor;
import org.springframework.web.servlet.mvc.Controller;
import org.springframework.web.servlet.mvc.SimpleControllerHandlerAdapter;
import org.springframework.web.servlet.view.InternalResourceViewResolver;
import org.springframework.web.servlet.view.ViewResolver;

import static org.junit.Assert.*;

public class ViewRenderingTest {
    private final List<String> events = new ArrayList<>();
    private final Map<String, Object> attributes = new LinkedHashMap<>();
    private final List<Exception> completionErrors = new ArrayList<>();
    private String forwardedPath;
    private boolean missingDispatcher;
    private IOException forwardFailure;

    private final HttpServletResponse response = (HttpServletResponse) Proxy.newProxyInstance(
        HttpServletResponse.class.getClassLoader(), new Class<?>[] {HttpServletResponse.class},
        (proxy, method, args) -> { throw new AssertionError("Unexpected response call: " + method.getName()); });

    private HttpServletRequest request() {
        return (HttpServletRequest) Proxy.newProxyInstance(HttpServletRequest.class.getClassLoader(),
            new Class<?>[] {HttpServletRequest.class}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getMethod": return "GET";
                    case "setAttribute": attributes.put((String) args[0], args[1]); return null;
                    case "getRequestDispatcher":
                        forwardedPath = (String) args[0];
                        if (missingDispatcher) return null;
                        return new RequestDispatcher() {
                            @Override public void forward(ServletRequest req, ServletResponse resp) throws IOException {
                                assertSame(proxy, req);
                                assertSame(response, resp);
                                events.add("forward");
                                if (forwardFailure != null) throw forwardFailure;
                            }
                            @Override public void include(ServletRequest req, ServletResponse resp) {
                                fail("Expected forward, not include");
                            }
                        };
                    default: throw new AssertionError("Unexpected request call: " + method.getName());
                }
            });
    }

    private class ServletFixture extends DispatcherServlet {
        ServletFixture(ModelAndView mv, ViewResolver... resolvers) throws ServletException {
            Controller controller = (req, resp) -> { events.add("controller"); return mv; };
            HandlerMapping mapping = req -> {
                HandlerExecutionChain chain = new HandlerExecutionChain(controller);
                chain.addInterceptor(new HandlerInterceptor() {
                    @Override public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler) {
                        events.add("pre");
                        return true;
                    }
                    @Override public void postHandle(HttpServletRequest req, HttpServletResponse resp,
                                                     Object handler, ModelAndView result) {
                        events.add("post");
                        assertSame(mv, result);
                        if (result != null) result.addObject("shared", "from interceptor");
                    }
                    @Override public void afterCompletion(HttpServletRequest req, HttpServletResponse resp,
                                                          Object handler, Exception failure) {
                        events.add("after");
                        completionErrors.add(failure);
                    }
                });
                return chain;
            };
            Map<String, ViewResolver> resolverBeans = new LinkedHashMap<>();
            for (int i = 0; i < resolvers.length; i++) resolverBeans.put("resolver" + i, resolvers[i]);
            // Supply ordered beans; production onRefresh, dispatch, adapter and render remain intact.
            ApplicationContext context = (ApplicationContext) Proxy.newProxyInstance(
                ApplicationContext.class.getClassLoader(), new Class<?>[] {ApplicationContext.class},
                (proxy, method, args) -> {
                    if (!method.getName().equals("getBeansOfType")) throw new AssertionError(method.getName());
                    if (args[0] == HandlerMapping.class) return Map.of("mapping", mapping);
                    if (args[0] == HandlerAdapter.class) return Map.of("adapter", new SimpleControllerHandlerAdapter());
                    if (args[0] == ViewResolver.class) return resolverBeans;
                    if (args[0] == org.springframework.web.method.HandlerExceptionResolver.class) return Map.of();
                    throw new AssertionError("Unexpected bean type: " + args[0]);
                });
            onRefresh(context);
        }
        void execute() throws Exception { service(request(), response); }
    }

    private void assertCompletedWith(Exception failure) {
        assertEquals(1, completionErrors.size());
        assertSame(failure, completionErrors.get(0));
        assertEquals("after", events.getLast());
    }

    @Test public void xmlConfiguredResolverForwardsModelAfterPostHandleExactlyOnce() throws Exception {
        ClassPathXmlApplicationContext context = new ClassPathXmlApplicationContext("classpath:mvc/views.xml");
        try {
            ViewResolver resolver = context.getBean("viewResolver", ViewResolver.class);
            Object user = new Object();
            new ServletFixture(new ModelAndView("user/detail").addObject("user", user), resolver).execute();
            assertEquals("/WEB-INF/views/user/detail.jsp", forwardedPath);
            assertSame(user, attributes.get("user"));
            assertEquals("from interceptor", attributes.get("shared"));
            assertEquals(List.of("pre", "controller", "post", "forward", "after"), events);
            assertCompletedWith(null);
        } finally { context.close(); }
    }

    @Test public void nullResultSkipsAllResolvers() throws Exception {
        new ServletFixture(null, name -> { throw new AssertionError("Should not resolve a null result"); }).execute();
        assertEquals(List.of("pre", "controller", "post", "after"), events);
        assertCompletedWith(null);
    }

    @Test public void resolverChainSkipsNullAndStopsAtFirstView() throws Exception {
        new ServletFixture(new ModelAndView("detail"), name -> {
            assertEquals("detail", name); events.add("skip"); return null;
        }, name -> {
            events.add("resolve");
            return (model, req, resp) -> {
                assertEquals("from interceptor", model.get("shared"));
                assertSame(response, resp); events.add("render");
            };
        }, name -> { throw new AssertionError("Must stop after first resolved view"); }).execute();
        assertEquals(List.of("pre", "controller", "post", "skip", "resolve", "render", "after"), events);
        assertCompletedWith(null);
    }

    @Test public void missingResolversFailClearly() throws Exception {
        ServletFixture servlet = new ServletFixture(new ModelAndView("missing"));
        ServletException failure = assertThrows(ServletException.class, servlet::execute);
        assertEquals("Cannot resolve view: missing", failure.getMessage());
        assertCompletedWith(failure);
    }

    @Test public void allResolversReturningNullFailClearly() throws Exception {
        ServletFixture servlet = new ServletFixture(new ModelAndView("missing"), name -> null, name -> null);
        ServletException failure = assertThrows(ServletException.class, servlet::execute);
        assertEquals("Cannot resolve view: missing", failure.getMessage());
        assertCompletedWith(failure);
    }

    @Test public void nullEmptyAndBlankViewNamesFailBeforeResolution() throws Exception {
        for (String name : new String[] {null, "", "   "}) {
            events.clear(); completionErrors.clear();
            ServletFixture servlet = new ServletFixture(new ModelAndView(name), value -> {
                throw new AssertionError("Invalid name must not reach resolver");
            });
            ServletException failure = assertThrows(ServletException.class, servlet::execute);
            assertEquals("View name must not be empty", failure.getMessage());
            assertCompletedWith(failure);
        }
    }

    @Test public void resolverFailureReachesCompletionUnchanged() throws Exception {
        ServletException failure = new ServletException("resolver failed");
        ServletFixture servlet = new ServletFixture(new ModelAndView("detail"), name -> { throw failure; });
        assertSame(failure, assertThrows(ServletException.class, servlet::execute));
        assertCompletedWith(failure);
    }

    @Test public void missingRequestDispatcherFailsClearly() throws Exception {
        missingDispatcher = true;
        ServletFixture servlet = new ServletFixture(new ModelAndView("detail"),
            new InternalResourceViewResolver("/views/", ".jsp"));
        ServletException failure = assertThrows(ServletException.class, servlet::execute);
        assertEquals("Cannot forward to view: /views/detail.jsp", failure.getMessage());
        assertFalse(events.contains("forward"));
        assertCompletedWith(failure);
    }

    @Test public void forwardFailureReachesCompletionUnchanged() throws Exception {
        forwardFailure = new IOException("forward failed");
        ServletFixture servlet = new ServletFixture(new ModelAndView("detail"),
            new InternalResourceViewResolver("/views/", ".jsp"));
        assertSame(forwardFailure, assertThrows(IOException.class, servlet::execute));
        assertEquals(List.of("pre", "controller", "post", "forward", "after"), events);
        assertCompletedWith(forwardFailure);
    }
}
