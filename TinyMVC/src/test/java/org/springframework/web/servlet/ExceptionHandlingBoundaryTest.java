package org.springframework.web.servlet;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import jakarta.servlet.http.*;
import org.junit.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.web.servlet.mvc.SimpleControllerHandlerAdapter;
import org.springframework.web.bind.MethodNotAllowedException;
import org.springframework.web.enums.RequestMethod;
import org.springframework.web.method.DefaultHandlerExceptionResolver;
import static org.junit.Assert.*;

public class ExceptionHandlingBoundaryTest {
    private DispatcherServlet servlet(HandlerMapping... mappings) throws Exception {
        DispatcherServlet servlet=new DispatcherServlet();
        Map<String,HandlerMapping> beans=new LinkedHashMap<>();
        for(int i=0;i<mappings.length;i++) beans.put("mapping"+i,mappings[i]);
        // Keep mapping order explicit while exercising production initialization.
        ApplicationContext context=(ApplicationContext)Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{ApplicationContext.class},(proxy,method,args)-> {
                if(!method.getName().equals("getBeansOfType")) throw new AssertionError(method.getName());
                if(args[0]==HandlerMapping.class) return beans;
                if(args[0]==HandlerAdapter.class) return Map.of("adapter",new SimpleControllerHandlerAdapter());
                return Map.of();
            });
        servlet.onRefresh(context);
        return servlet;
    }
    private HttpServletRequest request() {
        return request("PUT");
    }
    private HttpServletRequest request(String httpMethod) {
        return (HttpServletRequest)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{HttpServletRequest.class},
            (proxy,method,args)-> {
                if(method.getName().equals("getRequestURI")) return "/app/users";
                if(method.getName().equals("getMethod")) return httpMethod;
                throw new AssertionError(method.getName());
            });
    }
    private HandlerMapping mismatch(RequestMethod... methods) {
        return request -> { throw new MethodNotAllowedException("/users",methods); };
    }
    @Test public void laterMappingCanMatchAfterEarlier405() throws Exception {
        HandlerExecutionChain expected=new HandlerExecutionChain(new Object());
        assertSame(expected,servlet(mismatch(RequestMethod.GET),req->expected).getHandler(request()));
    }
    @Test public void allMismatchesMergeAndDeduplicateAllowedMethods() throws Exception {
        DispatcherServlet servlet=servlet(mismatch(RequestMethod.GET),req->null,
            mismatch(RequestMethod.POST,RequestMethod.GET));
        MethodNotAllowedException failure=assertThrows(MethodNotAllowedException.class,()->servlet.getHandler(request()));
        assertArrayEquals(new RequestMethod[]{RequestMethod.GET,RequestMethod.HEAD,RequestMethod.POST,RequestMethod.OPTIONS},failure.getMethods());
        assertEquals("/app/users",failure.getPath());
    }
    @Test public void noMatchingPathsReturnsNull() throws Exception {
        assertNull(servlet(req->null,req->null).getHandler(request()));
    }
    @Test public void automaticOptionsMergesAllMappingsAndUsesItsAdapter() throws Exception {
        DispatcherServlet servlet=servlet(mismatch(RequestMethod.GET),req->null,
            mismatch(RequestMethod.POST,RequestMethod.GET));
        HandlerExecutionChain chain=servlet.getHandler(request("OPTIONS"));
        var adapter=new org.springframework.web.servlet.mvc.OptionsHandlerAdapter();
        assertTrue(adapter.supports(chain.getHandler()));
        MockMvcExchange exchange=new MockMvcExchange("/users");
        exchange.httpMethod="OPTIONS";
        assertNull(adapter.handle(exchange.request,exchange.response,chain.getHandler()));
        assertEquals(200,exchange.status);
        assertEquals("GET, HEAD, POST, OPTIONS",exchange.headers.get("Allow"));
        assertEquals("",exchange.body());
    }
    @Test public void laterExplicitOptionsWinsOverEarlierMethodMismatch() throws Exception {
        HandlerExecutionChain explicit=new HandlerExecutionChain(new Object());
        assertSame(explicit,servlet(mismatch(RequestMethod.GET),req->explicit)
            .getHandler(request("OPTIONS")));
    }
    @Test public void writeFailurePreservesBothExceptions() {
        Exception original=new IllegalStateException("business failure");
        IOException writeFailure=new IOException("disconnected");
        HttpServletResponse response=(HttpServletResponse)Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{HttpServletResponse.class},(proxy,method,args)->switch(method.getName()) {
                case "isCommitted" -> false;
                case "resetBuffer","setStatus","setContentType" -> null;
                case "getOutputStream" -> throw writeFailure;
                default -> throw new AssertionError(method.getName());
            });
        RuntimeException failure=assertThrows(RuntimeException.class,
            ()->new DefaultHandlerExceptionResolver().resolveException(request(),response,null,original));
        assertSame(writeFailure,failure.getCause());
        assertArrayEquals(new Throwable[]{original},failure.getSuppressed());
    }
}
