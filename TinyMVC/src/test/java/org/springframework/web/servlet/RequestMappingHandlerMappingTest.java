package org.springframework.web.servlet;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.stereotype.Controller;
import org.springframework.web.HandlerInterceptor;
import org.springframework.web.annotations.RequestMapping;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.junit.Assert.*;

public class RequestMappingHandlerMappingTest {
    @Controller
    @RequestMapping("users/")
    public static class Users {
        public Users() { throw new AssertionError("Mapping must not instantiate controllers"); }
        @RequestMapping("/detail/") public String detail() { return "detail"; }
        @RequestMapping public String index() { return "index"; }
        @RequestMapping("static") public static void staticMethod() { }
        @RequestMapping("private") private void privateMethod() { }
        public void unannotated() { }
    }

    @Controller
    public static class Root {
        @RequestMapping public void index() { }
        @RequestMapping("hello") public void hello() { }
    }

    public static class NotController {
        @RequestMapping("/ignored") public void ignored() { }
    }

    @Controller
    @RequestMapping("/users")
    public static class Duplicate {
        @RequestMapping("detail") public void conflict() { }
    }

    @Controller
    public static class DuplicateMethods {
        @RequestMapping("/same") public void first() { }
        @RequestMapping("same/") public void second() { }
    }

    public static class GenericBase<T> {
        public T value() { return null; }
        @RequestMapping("/inherited") public void inherited() { }
    }

    @Controller
    public static class GenericController extends GenericBase<String> {
        @Override @RequestMapping("/generic") public String value() { return "value"; }
    }

    private RequestMappingHandlerMapping mapping(Class<?>... types) throws Exception {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        for (Class<?> type : types) {
            factory.registerBeanDefinition(type.getSimpleName(), new BeanDefinition(type));
        }
        RequestMappingHandlerMapping mapping = new RequestMappingHandlerMapping();
        mapping.setBeanFactory(factory);
        mapping.afterPropertiesSet();
        return mapping;
    }

    private HttpServletRequest request(String uri, String contextPath) {
        Map<String, Object> attributes = new HashMap<>();
        return (HttpServletRequest) Proxy.newProxyInstance(HttpServletRequest.class.getClassLoader(),
            new Class<?>[] {HttpServletRequest.class}, (proxy, method, args) -> switch (method.getName()) {
                case "getRequestURI" -> uri;
                case "getMethod" -> "GET";
                case "getContextPath" -> contextPath;
                case "setAttribute" -> {
                    if (args[1] == null) attributes.remove(args[0]);
                    else attributes.put((String) args[0], args[1]);
                    yield null;
                }
                case "getAttribute" -> attributes.get(args[0]);
                case "removeAttribute" -> { attributes.remove(args[0]); yield null; }
                default -> throw new AssertionError("Unexpected request call: " + method.getName());
            });
    }

    private HandlerMethod handler(RequestMappingHandlerMapping mapping, String path) throws Exception {
        HandlerExecutionChain chain = mapping.getHandler(request(path, ""));
        assertNotNull("Missing route: " + path, chain);
        assertTrue(chain.getHandler() instanceof HandlerMethod);
        return (HandlerMethod) chain.getHandler();
    }

    @Test public void combinesPathsAndRegistersMetadataWithoutCreatingController() throws Exception {
        RequestMappingHandlerMapping mapping = mapping(Users.class);
        HandlerMethod detail = handler(mapping, "/users/detail");
        assertEquals("Users", detail.getBeanName());
        assertEquals(Users.class.getMethod("detail"), detail.getMethod());
        assertEquals(Users.class.getMethod("index"), handler(mapping, "/users").getMethod());
        assertTrue(mapping.getHandler(request("/users/detail", "")).getInterceptorList().isEmpty());
    }

    @Test public void supportsRootAndMethodOnlyPaths() throws Exception {
        RequestMappingHandlerMapping mapping = mapping(Root.class);
        assertEquals(Root.class.getMethod("index"), handler(mapping, "/").getMethod());
        assertEquals(Root.class.getMethod("hello"), handler(mapping, "/hello").getMethod());
    }

    @Test public void stripsContextPathBeforeLookup() throws Exception {
        RequestMappingHandlerMapping mapping = mapping(Users.class);
        HandlerExecutionChain chain = mapping.getHandler(request("/app/users/detail", "/app"));
        assertNotNull(chain);
        assertEquals(Users.class.getMethod("detail"), ((HandlerMethod) chain.getHandler()).getMethod());
    }

    @Test public void filtersNonControllersStaticPrivateAndUnannotatedMethods() throws Exception {
        RequestMappingHandlerMapping mapping = mapping(Users.class, NotController.class);
        for (String path : List.of("/ignored", "/users/static", "/users/private", "/users/unannotated")) {
            assertNull(path, mapping.getHandler(request(path, "")));
        }
    }

    @Test public void unknownAndTrailingSlashPathsDoNotMatch() throws Exception {
        RequestMappingHandlerMapping mapping = mapping(Users.class);
        for (String path : List.of("/missing", "/users/detail/", "/users/", "/users//detail")) {
            assertNull(path, mapping.getHandler(request(path, "")));
        }
    }

    @Test public void duplicateNormalizedPathsAcrossControllersFailWithBothTargets() {
        BeansException failure = assertThrows(BeansException.class, () -> mapping(Users.class, Duplicate.class));
        assertTrue(failure.getMessage().contains("/users/detail"));
        assertTrue(failure.getMessage().contains("Users ->"));
        assertTrue(failure.getMessage().contains("Duplicate ->"));
        assertTrue(failure.getMessage().contains("detail()"));
        assertTrue(failure.getMessage().contains("conflict()"));
    }

    @Test public void duplicatePathsWithinControllerAlsoFail() {
        BeansException failure = assertThrows(BeansException.class, () -> mapping(DuplicateMethods.class));
        assertTrue(failure.getMessage().contains("/same"));
        assertTrue(failure.getMessage().contains("first()"));
        assertTrue(failure.getMessage().contains("second()"));
    }

    @Test public void ignoresCompilerBridgeMethodsAndIncludesInheritedPublicMethods() throws Exception {
        assertTrue(Arrays.stream(GenericController.class.getDeclaredMethods()).anyMatch(m -> m.isBridge()));
        RequestMappingHandlerMapping mapping = mapping(GenericController.class);
        HandlerMethod value = handler(mapping, "/generic");
        assertFalse(value.getMethod().isBridge());
        assertEquals(String.class, value.getMethod().getReturnType());
        assertEquals(GenericBase.class.getMethod("inherited"), handler(mapping, "/inherited").getMethod());
    }

    @Test public void requestsHaveIndependentChainsAndPreserveConfiguredInterceptorOrder() throws Exception {
        RequestMappingHandlerMapping mapping = mapping(Root.class);
        List<String> events = new ArrayList<>();
        HandlerInterceptor first = recordingInterceptor("first", events);
        HandlerInterceptor second = recordingInterceptor("second", events);
        List<HandlerInterceptor> configured = new ArrayList<>(List.of(first, second));
        mapping.setInterceptors(configured);
        configured.clear();
        HandlerExecutionChain a = mapping.getHandler(request("/hello", ""));
        HandlerExecutionChain b = mapping.getHandler(request("/hello", ""));
        assertNotSame(a, b);
        assertSame(a.getHandler(), b.getHandler());
        assertEquals(List.of(first, second), a.getInterceptorList());
        assertEquals(List.of(first, second), b.getInterceptorList());
        assertTrue(a.applyPreHandle(null, null, a.getHandler()));
        assertTrue(b.applyPreHandle(null, null, b.getHandler()));
        a.triggerAfterCompletion(null, null, null);
        b.triggerAfterCompletion(null, null, null);
        assertEquals(List.of("first.pre", "second.pre", "first.pre", "second.pre",
            "second.after", "first.after", "second.after", "first.after"), events);
    }

    private HandlerInterceptor recordingInterceptor(String name, List<String> events) {
        return new HandlerInterceptor() {
            @Override public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler) {
                events.add(name + ".pre"); return true;
            }
            @Override public void afterCompletion(HttpServletRequest req, HttpServletResponse resp,
                                                  Object handler, Exception failure) {
                assertNull(failure); events.add(name + ".after");
            }
        };
    }

    @Test public void xmlStartupInjectsFactoryAndInitializesMappings() throws Exception {
        ClassPathXmlApplicationContext context = new ClassPathXmlApplicationContext("classpath:mvc/request-mapping.xml");
        try {
            RequestMappingHandlerMapping mapping = context.getBean("mapping", RequestMappingHandlerMapping.class);
            assertEquals("users", handler(mapping, "/users/detail").getBeanName());
        } finally { context.close(); }
    }

    @Test public void duplicateRouteFailsDuringActualContextStartup() {
        BeansException failure = assertThrows(BeansException.class,
            () -> new ClassPathXmlApplicationContext("classpath:mvc/request-mapping-duplicate.xml"));
        StringBuilder messages = new StringBuilder();
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            messages.append(cause.getMessage()).append('\n');
        }
        assertTrue(messages.toString(), messages.toString().contains("Ambiguous mapping '/users/detail'"));
        assertTrue(messages.toString().contains("users ->"));
        assertTrue(messages.toString().contains("duplicate ->"));
    }
}
