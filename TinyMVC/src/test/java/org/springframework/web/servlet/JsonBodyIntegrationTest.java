package org.springframework.web.servlet;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Controller;
import org.springframework.web.HandlerInterceptor;
import org.springframework.web.annotations.RequestBody;
import org.springframework.web.annotations.RequestMapping;
import org.springframework.web.annotations.ResponseBody;
import org.springframework.web.bind.RequestParameterException;
import org.springframework.web.bind.UnsupportedMediaTypeException;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.servlet.view.ViewResolver;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.Assert.*;

/** Real XML startup, handler mapping, adapter, Jackson and DispatcherServlet. */
public class JsonBodyIntegrationTest {
    public record User(String name, int age) { }
    @Controller
    public static class JsonController {
        int calls;
        @RequestMapping("/echo") @ResponseBody
        public User echo(@RequestBody User user) { calls++; return user; }
        @RequestMapping("/list") @ResponseBody
        public List<User> list(@RequestBody List<User> users) {
            calls++;
            assertEquals(User.class, users.getFirst().getClass());
            return users;
        }
        @RequestMapping("/optional") @ResponseBody
        public User optional(@RequestBody(required=false) User user) { calls++; return user; }
        @RequestMapping("/primitive") @ResponseBody
        public int primitive(@RequestBody int value) { calls++; return value; }
        @RequestMapping("/optional-primitive") @ResponseBody
        public int optionalPrimitive(@RequestBody(required=false) int value) { calls++; return value; }
        @RequestMapping("/string") @ResponseBody
        public String string() { calls++; return "hello"; }
        @RequestMapping("/null") @ResponseBody
        public User empty() { calls++; return null; }
        @RequestMapping("/void") @ResponseBody
        public void completed() { calls++; }
        @RequestMapping("/view")
        public String view() { calls++; return "hello"; }
        @RequestMapping(value="/post-only", method=org.springframework.web.enums.RequestMethod.GET) @ResponseBody
        public String getOnly() { calls++; return "hello"; }
        @RequestMapping("/server-error") @ResponseBody
        public String serverError() { calls++; throw new IllegalStateException("private database detail"); }
    }
    public static class BaseController {
        @RequestMapping("/class-body") public User inherited() { return new User("class-level", 18); }
    }
    @Controller @ResponseBody
    public static class ClassBodyController extends BaseController { }

    public static class RecordingViewResolver implements ViewResolver {
        int resolutions;
        int renders;
        String viewName;
        @Override public org.springframework.web.servlet.view.View resolveViewName(String name) {
            resolutions++; viewName=name;
            return (model,request,response) -> renders++;
        }
    }
    private static class InspectableServlet extends DispatcherServlet {
        ApplicationContext context;
        @Override protected void onRefresh(ApplicationContext context) throws ServletException {
            this.context=context; super.onRefresh(context);
        }
    }
    private InspectableServlet servlet;
    private JsonController controller;
    private RecordingViewResolver views;
    private final List<String> events=new ArrayList<>();
    private final List<Exception> completionErrors=new ArrayList<>();
    private static final JsonMapper JSON=JsonMapper.builder().build();

    @Before public void start() throws Exception {
        servlet=new InspectableServlet();
        ServletConfig config=(ServletConfig)Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{ServletConfig.class},(proxy,method,args)->switch(method.getName()) {
                case "getInitParameter" -> "contextConfigLocation".equals(args[0]) ? "classpath:mvc/json-body.xml" : null;
                case "getServletName" -> "json-test";
                case "getServletContext" -> null;
                default -> throw new AssertionError(method.getName());
            });
        servlet.init(config);
        controller=servlet.context.getBean("controller",JsonController.class);
        views=servlet.context.getBean("views",RecordingViewResolver.class);
        servlet.context.getBean("mapping",RequestMappingHandlerMapping.class).setInterceptors(List.of(new HandlerInterceptor() {
            @Override public boolean preHandle(HttpServletRequest req,HttpServletResponse resp,Object h) {
                events.add("pre"); return true;
            }
            @Override public void postHandle(HttpServletRequest req,HttpServletResponse resp,Object h,ModelAndView mv) {
                events.add("post");
            }
            @Override public void afterCompletion(HttpServletRequest req,HttpServletResponse resp,Object h,Exception ex) {
                events.add("after"); completionErrors.add(ex);
            }
        }));
    }
    @After public void stop() { if(servlet!=null) servlet.destroy(); }

    private static class Exchange {
        final ByteArrayInputStream input;
        final ByteArrayOutputStream output=new ByteArrayOutputStream();
        boolean inputClosed;
        boolean outputClosed;
        int status=200;
        int errorCalls;
        int writerCalls;
        String contentType;
        String errorMessage;
        String allow;
        final ServletInputStream inputStream;
        final ServletOutputStream outputStream;
        Exchange(String body) {
            input=new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8));
            inputStream=new ServletInputStream() {
                public int read() { return input.read(); }
                public boolean isFinished() { return input.available()==0; }
                public boolean isReady() { return true; }
                public void setReadListener(ReadListener listener) { }
                public void close() { inputClosed=true; }
            };
            outputStream=new ServletOutputStream() {
                public void write(int b) { output.write(b); }
                public boolean isReady() { return true; }
                public void setWriteListener(WriteListener listener) { }
                public void close() { outputClosed=true; }
            };
        }
        String body() { return output.toString(StandardCharsets.UTF_8); }
    }
    private Exchange send(String path,String body,String contentType) throws Exception {
        Exchange exchange=new Exchange(body);
        Map<String, Object> attributes = new HashMap<>();
        HttpServletRequest request=(HttpServletRequest)Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{HttpServletRequest.class},(proxy,method,args)->switch(method.getName()) {
                case "getMethod" -> "POST";
                case "getRequestURI" -> "/app"+path;
                case "getContextPath" -> "/app";
                case "setAttribute" -> {
                    if (args[1] == null) attributes.remove(args[0]);
                    else attributes.put((String) args[0], args[1]);
                    yield null;
                }
                case "getAttribute" -> attributes.get(args[0]);
                case "removeAttribute" -> { attributes.remove(args[0]); yield null; }
                case "getContentType" -> contentType;
                case "getInputStream" -> exchange.inputStream;
                case "getContentLength" -> -1;
                case "getContentLengthLong" -> -1L;
                default -> throw new AssertionError("Unexpected request call: "+method.getName());
            });
        HttpServletResponse response=(HttpServletResponse)Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{HttpServletResponse.class},(proxy,method,args)-> {
                switch(method.getName()) {
                    case "getOutputStream": exchange.writerCalls++; return exchange.outputStream;
                    case "setContentType": exchange.contentType=(String)args[0]; return null;
                    case "isCommitted": return false;
                    case "resetBuffer": exchange.output.reset(); return null;
                    case "setStatus": exchange.status=(Integer)args[0]; return null;
                    case "setHeader":
                        assertEquals("Allow", args[0]); exchange.allow=(String)args[1]; return null;
                    case "sendError": exchange.errorCalls++; exchange.status=(Integer)args[0];
                        exchange.errorMessage=args.length>1 ? (String)args[1] : null; return null;
                    default: throw new AssertionError("Unexpected response call: "+method.getName());
                }
            });
        servlet.service(request,response);
        return exchange;
    }
    private void assertJson(Exchange exchange,String expected) throws Exception {
        assertEquals(200,exchange.status);
        assertEquals(0,exchange.errorCalls);
        assertEquals("application/json",exchange.contentType);
        assertEquals(JSON.readTree(expected),JSON.readTree(exchange.body()));
        assertEquals(0,views.resolutions);
        assertEquals(0,views.renders);
    }
    private void assertFailure(Exchange exchange,int status,Class<? extends Exception> type) throws Exception {
        assertEquals(status,exchange.status);
        assertEquals(0,exchange.errorCalls);
        assertEquals("application/json",exchange.contentType);
        var error=JSON.readTree(exchange.body());
        assertEquals(status,error.get("status").asInt());
        assertFalse(error.get("message").asString().isBlank());
        assertTrue(error.get("path").asString().startsWith("/app/"));
        assertEquals(0,controller.calls);
        assertEquals(0,views.resolutions);
        assertEquals(List.of("pre","after"),events);
        assertEquals(1,completionErrors.size());
        assertTrue(type.isInstance(completionErrors.getFirst()));
    }
    @Test public void objectBodyAndMethodResponseBodyRoundTripUnicodeExactlyOnce() throws Exception {
        String json="{\"name\":\"小明\",\"age\":18}";
        assertJson(send("/echo",json,"application/json;charset=UTF-8"),json);
        assertEquals(1,controller.calls);
        assertEquals(List.of("pre","post","after"),events);
        assertEquals(1,completionErrors.size());
        assertNull(completionErrors.getFirst());
    }
    @Test public void genericCollectionElementsAreDeserializedAsDtos() throws Exception {
        String json="[{\"name\":\"Alice\",\"age\":21}]";
        assertJson(send("/list",json,"application/json"),json);
        assertEquals(1,controller.calls);
    }
    @Test public void classAnnotationAppliesToInheritedMethod() throws Exception {
        assertJson(send("/class-body","",null),"{\"name\":\"class-level\",\"age\":18}");
    }
    @Test public void responseBodyStringIsJsonStringNotViewName() throws Exception {
        assertJson(send("/string","",null),"\"hello\"");
        assertEquals(1,controller.calls);
    }
    @Test public void unannotatedStringStillUsesViewResolver() throws Exception {
        Exchange exchange=send("/view","",null);
        assertEquals("hello",views.viewName);
        assertEquals(1,views.resolutions);
        assertEquals(1,views.renders);
        assertEquals(0,exchange.writerCalls);
        assertEquals(1,controller.calls);
    }
    @Test public void nullAndVoidResponsesDoNotWriteOrResolveView() throws Exception {
        for(String path:List.of("/null","/void")) {
            Exchange exchange=send(path,"",null);
            assertEquals(200,exchange.status);
            assertEquals(0,exchange.writerCalls);
            assertEquals("",exchange.body());
        }
        assertEquals(2,controller.calls);
        assertEquals(0,views.resolutions);
    }
    @Test public void requiredEmptyBodyReturns400() throws Exception {
        assertFailure(send("/echo","",null),400,RequestParameterException.class);
    }
    @Test public void requiredJsonNullReturns400() throws Exception {
        assertFailure(send("/echo","null","application/json"),400,RequestParameterException.class);
    }
    @Test public void optionalEmptyAndJsonNullArePassedAsNull() throws Exception {
        for(String body:List.of("","null")) {
            Exchange exchange=send("/optional",body,"application/json");
            assertEquals(200,exchange.status);
            assertEquals(0,exchange.errorCalls);
            assertEquals(0,exchange.writerCalls);
        }
        assertEquals(2,controller.calls);
        assertEquals(0,views.resolutions);
    }
    @Test public void validPrimitiveBodyIsAccepted() throws Exception {
        assertJson(send("/primitive","42","application/json"),"42");
        assertEquals(1,controller.calls);
    }
    @Test public void optionalPrimitiveCannotAcceptEmptyBody() throws Exception {
        assertFailure(send("/optional-primitive","","application/json"),400,RequestParameterException.class);
    }
    @Test public void malformedJsonReturns400BeforeControllerAndPostHandle() throws Exception {
        assertFailure(send("/echo","{","application/json"),400,RequestParameterException.class);
    }
    @Test public void incompatibleFieldTypeReturns400() throws Exception {
        assertFailure(send("/echo","{\"name\":\"Alice\",\"age\":\"abc\"}","application/json"),400,RequestParameterException.class);
    }
    @Test public void nonJsonMediaTypeReturns415() throws Exception {
        assertFailure(send("/echo","{}","text/plain"),415,UnsupportedMediaTypeException.class);
    }
    @Test public void missingMediaTypeWithBodyReturns415() throws Exception {
        assertFailure(send("/echo","{}",null),415,UnsupportedMediaTypeException.class);
    }
    @Test public void jsonLikeMediaTypeIsNotAccepted() throws Exception {
        assertFailure(send("/echo","{}","application/json-invalid"),415,UnsupportedMediaTypeException.class);
    }
    @Test public void servletStreamsRemainOpenAfterJsonReadAndWrite() throws Exception {
        Exchange exchange=send("/echo","{\"name\":\"Alice\",\"age\":21}","application/json");
        assertEquals(200,exchange.status);
        assertEquals(1,controller.calls);
        assertFalse(exchange.inputClosed);
        assertFalse(exchange.outputClosed);
    }

    @Test public void missingPathProduces404JsonWithoutRunningInterceptors() throws Exception {
        Exchange exchange=send("/missing","",null);
        assertEquals(404,exchange.status);
        var error=JSON.readTree(exchange.body());
        assertEquals(404,error.get("status").asInt());
        assertEquals("/app/missing",error.get("path").asString());
        assertTrue(events.isEmpty());
        assertEquals(0,controller.calls);
    }
    @Test public void methodMismatchProduces405JsonAndAllowHeader() throws Exception {
        Exchange exchange=send("/post-only","",null);
        assertEquals(405,exchange.status);
        assertEquals("GET, HEAD, OPTIONS",exchange.allow);
        assertEquals(405,JSON.readTree(exchange.body()).get("status").asInt());
        assertTrue(events.isEmpty());
        assertEquals(0,controller.calls);
    }
    @Test public void unexpectedExceptionProducesGeneric500AndPreservesCompletionFailure() throws Exception {
        Exchange exchange=send("/server-error","",null);
        assertEquals(500,exchange.status);
        assertEquals(500,JSON.readTree(exchange.body()).get("status").asInt());
        assertFalse(exchange.body().contains("private database detail"));
        assertEquals(List.of("pre","after"),events);
        assertEquals("private database detail",completionErrors.getFirst().getMessage());
        assertEquals(1,controller.calls);
    }
}
