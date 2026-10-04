package org.springframework.web.servlet;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.web.HandlerInterceptor;
import org.springframework.web.annotations.RequestParam;
import org.springframework.web.bind.RequestParameterException;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.method.RequestParamConverter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;
import org.springframework.web.servlet.view.ViewResolver;
import static org.junit.Assert.*;

public class RequestParamBindingTest {
    public static class Controller {
        int calls;
        public ModelAndView detail(@RequestParam("id") Long id,
                @RequestParam(value="page", defaultValue="1") int page,
                @RequestParam(value="keyword", required=false) String keyword) {
            calls++;
            return new ModelAndView("detail").addObject("id", id).addObject("page", page).addObject("keyword", keyword);
        }
        public ModelAndView optional(@RequestParam(value="id", required=false) Long id) {
            calls++; return new ModelAndView("detail").addObject("id", id);
        }
        public void primitive(@RequestParam(value="id", required=false) int id) { calls++; }
        public ModelAndView text(@RequestParam(value="text", defaultValue="") String text) {
            calls++; return new ModelAndView("detail").addObject("text", text);
        }
        public void badDefault(@RequestParam(value="id", defaultValue="abc") int id) { calls++; }
        public void blank(@RequestParam(" ") String value) { calls++; }
        public void unsupported(@RequestParam("value") Object value) { calls++; }
    }

    private final DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
    private final RequestMappingHandlerAdapter adapter = new RequestMappingHandlerAdapter();
    public RequestParamBindingTest() {
        factory.registerBeanDefinition("controller", new BeanDefinition(Controller.class));
        adapter.setBeanFactory(factory);
    }
    private HandlerMethod method(String name) {
        for (var method : Controller.class.getMethods()) {
            if (method.getName().equals(name)) return new HandlerMethod("controller", method);
        }
        throw new AssertionError(name);
    }
    private HttpServletRequest request(Map<String,String> parameters) {
        MockMvcExchange exchange = new MockMvcExchange("/parameters");
        exchange.parameters.putAll(parameters);
        return exchange.request;
    }
    private ModelAndView invoke(String name, Map<String,String> parameters) throws Exception {
        MockMvcExchange exchange = new MockMvcExchange("/parameters");
        exchange.parameters.putAll(parameters);
        return adapter.handle(exchange.request, exchange.response, method(name));
    }
    private int calls() { return factory.getBean("controller", Controller.class).calls; }

    @Test public void bindsArgumentsInDeclarationOrderAndInvokesOnce() throws Exception {
        var result = invoke("detail", Map.of("id","42", "page","3", "keyword","abc"));
        assertEquals(Map.of("id",42L,"page",3,"keyword","abc"), result.getModel());
        assertEquals(1, calls());
    }
    @Test public void missingValuesUseDefaultAndOptionalNull() throws Exception {
        var result = invoke("detail", Map.of("id","42"));
        assertEquals(1, result.getModel().get("page"));
        assertNull(result.getModel().get("keyword"));
        assertNull(invoke("optional", Map.of()).getModel().get("id"));
    }
    @Test public void emptyStringIsAValueAndEmptyDefaultIsSupported() throws Exception {
        assertEquals("", invoke("text", Map.of()).getModel().get("text"));
        assertEquals("", invoke("detail", Map.of("id","1","keyword","")).getModel().get("keyword"));
        assertThrows(RequestParameterException.class, () -> invoke("detail", Map.of("id","1","page","")));
        assertEquals(2, calls());
    }
    @Test public void missingRequiredAndOptionalPrimitiveFailWithoutInvocation() {
        assertThrows(RequestParameterException.class, () -> invoke("detail", Map.of()));
        assertThrows(RequestParameterException.class, () -> invoke("primitive", Map.of()));
        assertEquals(0, calls());
    }
    @Test public void invalidLaterArgumentPreventsControllerLookup() throws Exception {
        HandlerMethod absent = new HandlerMethod("absent", method("detail").getMethod());
        assertThrows(RequestParameterException.class,
            () -> adapter.handle(request(Map.of("id","1","page","abc")), null, absent));
        assertEquals(0, calls());
    }
    @Test public void configurationErrorsAreNotRequestParameterErrors() {
        assertThrows(IllegalStateException.class, () -> invoke("badDefault", Map.of()));
        assertThrows(IllegalStateException.class, () -> invoke("blank", Map.of()));
        assertThrows(IllegalStateException.class, () -> invoke("unsupported", Map.of()));
        assertEquals(0, calls());
    }
    @Test public void convertsSupportedPrimitiveAndWrapperTypes() throws Exception {
        RequestParamConverter converter = new RequestParamConverter();
        Object[][] cases = {{String.class,"abc","abc"}, {int.class,"12",12}, {Integer.class,"12",12},
            {long.class,"42",42L}, {Long.class,"42",42L}, {double.class,"1.5",1.5},
            {Double.class,"1.5",1.5}, {boolean.class,"TRUE",true}, {Boolean.class,"False",false}};
        for (Object[] row : cases) {
            assertEquals(row[2], converter.convert((String) row[1], (Class<?>) row[0], "value"));
        }
    }
    @Test public void rejectsInvalidNumbersOverflowAndBooleans() {
        RequestParamConverter converter = new RequestParamConverter();
        Object[][] cases = {{int.class,"abc"}, {Integer.class,"2147483648"},
            {Long.class,"9223372036854775808"}, {double.class,"abc"}, {boolean.class,"yes"}, {Boolean.class,""}};
        for (Object[] row : cases) {
            RequestParameterException failure = assertThrows(RequestParameterException.class,
                () -> converter.convert((String) row[1], (Class<?>) row[0], "value"));
            assertTrue(failure.getMessage().contains("value"));
            assertNotNull(failure.getCause());
        }
    }

    private class DispatchFixture extends DispatcherServlet {
        final List<String> events = new ArrayList<>();
        Exception completionFailure;
        ModelAndView rendered;
        final HandlerMethod handler;
        DispatchFixture(String name) throws ServletException {
            handler = method(name);
            HandlerMapping mapping = request -> chain();
            ViewResolver views = viewName -> (model, request, response) -> {
                events.add("render");
                rendered = new ModelAndView(viewName);
                model.forEach(rendered::addObject);
            };
            ApplicationContext context = (ApplicationContext) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{ApplicationContext.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("getBeansOfType")) throw new AssertionError(method.getName());
                    if (args[0] == HandlerMapping.class) return Map.of("mapping", mapping);
                    if (args[0] == HandlerAdapter.class) return Map.of("adapter", adapter);
                    if (args[0] == ViewResolver.class) return Map.of("views", views);
                    return Map.of();
                });
            onRefresh(context);
        }
        private HandlerExecutionChain chain() {
            HandlerExecutionChain chain = new HandlerExecutionChain(handler);
            chain.addInterceptor(new HandlerInterceptor() {
                @Override public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object h) {
                    events.add("pre"); return true;
                }
                @Override public void postHandle(HttpServletRequest req, HttpServletResponse resp, Object h, ModelAndView mv) {
                    events.add("post");
                }
                @Override public void afterCompletion(HttpServletRequest req, HttpServletResponse resp, Object h, Exception ex) {
                    events.add("after"); completionFailure = ex;
                }
            });
            return chain;
        }
    }
    @Test public void bindingErrorsWithoutResolverPropagateAndReachCompletion() throws Exception {
        for (Map<String,String> parameters : List.of(Map.<String,String>of(), Map.of("id","abc"), Map.of("id","1","page",""))) {
            DispatchFixture servlet = new DispatchFixture("detail");
            List<Integer> errors = new ArrayList<>();
            HttpServletResponse response = (HttpServletResponse) Proxy.newProxyInstance(
                HttpServletResponse.class.getClassLoader(), new Class<?>[]{HttpServletResponse.class}, (proxy,m,args) -> {
                    if (!m.getName().equals("sendError")) throw new AssertionError(m.getName());
                    errors.add((Integer) args[0]); assertNotNull(args[1]); return null;
                });
            RequestParameterException failure = assertThrows(RequestParameterException.class,
                () -> servlet.doDispatcher(request(parameters), response));
            assertTrue(errors.isEmpty());
            assertSame(failure, servlet.completionFailure);
            assertEquals(List.of("pre","after"), servlet.events);
            assertTrue(servlet.completionFailure instanceof RequestParameterException);
            assertNull(servlet.rendered);
        }
        assertEquals(0, calls());
    }
    @Test public void validArgumentsContinueThroughPostRenderAndCompletion() throws Exception {
        DispatchFixture servlet = new DispatchFixture("detail");
        servlet.doDispatcher(request(Map.of("id","42")), new MockMvcExchange("/parameters").response);
        assertEquals(List.of("pre","post","render","after"), servlet.events);
        assertEquals(42L, servlet.rendered.getModel().get("id"));
        assertNull(servlet.completionFailure);
        assertEquals(1, calls());
    }
    @Test public void invalidDefaultPropagatesAsServerErrorAndReachesCompletion() throws Exception {
        DispatchFixture servlet = new DispatchFixture("badDefault");
        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> servlet.doDispatcher(request(Map.of()), null));
        assertSame(failure, servlet.completionFailure);
        assertEquals(List.of("pre","after"), servlet.events);
        assertEquals(0, calls());
    }
}
