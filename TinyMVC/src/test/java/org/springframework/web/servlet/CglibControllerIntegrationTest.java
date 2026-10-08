package org.springframework.web.servlet;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletException;
import net.sf.cglib.proxy.Enhancer;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.junit.After;
import org.junit.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Controller;
import org.springframework.web.annotations.*;
import org.springframework.aop.TargetSource;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.web.servlet.view.View;
import org.springframework.web.servlet.view.ViewResolver;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.Assert.*;

/** XML startup, constructor injection, automatic proxying and MVC dispatch. */
public class CglibControllerIntegrationTest {
    public static class Messages {
        public String text(int id) { return "user:" + id; }
    }
    @Controller public static class Routes {
        static int constructions;
        private final Messages messages;
        private final IllegalArgumentException failure = new IllegalArgumentException("expected");
        public Routes(Messages messages) { constructions++; this.messages = messages; }
        @RequestMapping("/constructor/{id}") @ResponseBody @ResponseStatus(201)
        public String routeFind(@PathVariable("id") int id) { return messages.text(id); }
        @RequestMapping("/constructor-error") @ResponseBody
        public String routeFailure() { throw failure; }
        @ExceptionHandler(IllegalArgumentException.class) @ResponseBody @ResponseStatus(409)
        public String handleError(IllegalArgumentException ex) {
            assertSame(failure, ex);
            return messages.text(9);
        }
        @RequestMapping("/constructor-view")
        public ModelAndView routeView() { return new ModelAndView("sample").addObject("message", messages.text(3)); }
        public Messages dependency() { return messages; }
    }
    public interface Api { String routeApi(); }
    @Controller public static class InterfaceRoutes implements Api {
        static int constructions;
        private final Messages messages;
        public InterfaceRoutes(Messages messages) { constructions++; this.messages = messages; }
        @Override @RequestMapping("/interface") @ResponseBody
        public String routeApi() { return messages.text(5); }
    }
    @Controller public static class Plain {
        @RequestMapping("/plain") @ResponseBody
        public String plainRead() { return "plain"; }
    }
    public static class TrackingAdvice implements MethodInterceptor {
        final List<String> calls = new ArrayList<>();
        final List<Object> targets = new ArrayList<>();
        @Override public Object invoke(MethodInvocation invocation) throws Throwable {
            calls.add(invocation.getMethod().getName());
            targets.add(invocation.getThis());
            return invocation.proceed();
        }
    }
    public static class Views implements ViewResolver {
        @Override public View resolveViewName(String name) {
            return "sample".equals(name) ? (model, req, resp) -> resp.getWriter().write(model.get("message").toString()) : null;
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
    private void start(boolean force) throws Exception {
        Routes.constructions = 0;
        InterfaceRoutes.constructions = 0;
        servlet = new InspectableServlet();
        ServletConfig config = (ServletConfig) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{ServletConfig.class}, (proxy, method, args) -> switch (method.getName()) {
                case "getInitParameter" -> "contextConfigLocation".equals(args[0])
                    ? "classpath:mvc/cglib-controller-" + (force ? "class" : "default") + ".xml" : null;
                case "getServletName" -> "constructor-test";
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
    private TrackingAdvice advice() { return servlet.context.getBean(TrackingAdvice.class); }

    @Test public void noInterfaceControllerUsesInjectedTargetAndRunsConstructorAndAdviceOnce() throws Exception {
        start(false);
        Routes proxy = servlet.context.getBean(Routes.class);
        assertTrue(Enhancer.isEnhanced(proxy.getClass()));
        assertSame(servlet.context.getBean(Messages.class), proxy.dependency());
        MockMvcExchange exchange = send("/constructor/42");
        assertEquals(201, exchange.status);
        assertEquals("user:42", JSON.readTree(exchange.body()).asString());
        assertEquals("application/json", exchange.contentType);
        assertEquals(List.of("routeFind"), advice().calls);
        assertEquals(Routes.class, advice().targets.getFirst().getClass());
        assertNotSame(proxy, advice().targets.getFirst());
        assertEquals(1, Routes.constructions);
    }
    @Test public void localExceptionHandlerUsesInitializedTargetAndOriginalException() throws Exception {
        start(false);
        MockMvcExchange exchange = send("/constructor-error");
        assertEquals(409, exchange.status);
        assertEquals("user:9", JSON.readTree(exchange.body()).asString());
        assertEquals(List.of("routeFailure"), advice().calls);
        assertEquals(1, Routes.constructions);
    }
    @Test public void proxiedControllerCanRenderView() throws Exception {
        start(false);
        MockMvcExchange exchange = send("/constructor-view");
        assertEquals(200, exchange.status);
        assertEquals("user:3", exchange.body());
        assertEquals(List.of("routeView"), advice().calls);
        assertEquals(1, Routes.constructions);
    }
    @Test public void automaticProxyCreatorHonorsForceClassProxyForInterfaceController() throws Exception {
        start(true);
        Object proxy = servlet.context.getBean("interfaceRoutes");
        assertTrue(Enhancer.isEnhanced(proxy.getClass()));
        assertTrue(proxy instanceof InterfaceRoutes);
        MockMvcExchange exchange = send("/interface");
        assertEquals(200, exchange.status);
        assertEquals("user:5", JSON.readTree(exchange.body()).asString());
        assertEquals(List.of("routeApi"), advice().calls);
        assertEquals(1, InterfaceRoutes.constructions);
    }
    @Test public void defaultInterfaceProxyRemainsJdkAndUnmatchedMethodSkipsAdvice() throws Exception {
        start(false);
        // Check proxy selection only: invoking a JDK-proxied MVC handler is outside this feature.
        assertTrue(Proxy.isProxyClass(servlet.context.getBean("interfaceRoutes").getClass()));
        assertEquals("plain", JSON.readTree(send("/plain").body()).asString());
        assertTrue(advice().calls.isEmpty());
    }
    @Test public void cachedProxyClassDoesNotShareTargetBetweenInstances() {
        Routes.constructions = 0;
        Messages first = new Messages();
        Messages second = new Messages();
        ProxyFactory factoryA = new ProxyFactory();
        factoryA.setTargetSource(new TargetSource(new Routes(first)));
        ProxyFactory factoryB = new ProxyFactory();
        factoryB.setTargetSource(new TargetSource(new Routes(second)));
        Routes proxyA = (Routes) factoryA.getProxy();
        Routes proxyB = (Routes) factoryB.getProxy();
        assertNotSame(proxyA, proxyB);
        assertSame(proxyA.getClass(), proxyB.getClass());
        assertSame(first, proxyA.dependency());
        assertSame(second, proxyB.dependency());
        assertSame(first, proxyA.dependency());
        assertEquals(2, Routes.constructions);
    }
}
