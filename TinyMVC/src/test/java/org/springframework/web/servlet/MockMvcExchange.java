package org.springframework.web.servlet;

import java.io.ByteArrayOutputStream;
import java.io.PrintWriter;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import jakarta.servlet.*;
import jakarta.servlet.http.*;

/** Request-local attributes and buffered response for MVC tests; no real JSP engine. */
final class MockMvcExchange {
    final Map<String, Object> attributes = new HashMap<>();
    final Map<String, String> parameters = new HashMap<>();
    final Map<String, String> headers = new HashMap<>();
    final ByteArrayOutputStream output = new ByteArrayOutputStream();
    final HttpServletRequest request;
    final HttpServletResponse response;
    int status = 200;
    int forwards;
    int resets;
    boolean committed;
    String contentType;
    String httpMethod = "GET";
    String forwardedPath;
    Map<String, Object> forwardedAttributes = Map.of();
    private final PrintWriter writer = new PrintWriter(output, false, StandardCharsets.UTF_8);
    private final ServletOutputStream stream = new ServletOutputStream() {
        @Override public void write(int value) { output.write(value); }
        @Override public boolean isReady() { return true; }
        @Override public void setWriteListener(WriteListener listener) { }
        @Override public void flush() { committed = true; }
    };

    MockMvcExchange(String path) {
        request = (HttpServletRequest) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{HttpServletRequest.class}, (proxy, method, args) -> switch (method.getName()) {
                case "getMethod" -> httpMethod;
                case "getRequestURI" -> "/app" + path;
                case "getContextPath" -> "/app";
                case "getParameter" -> parameters.get(args[0]);
                case "getAttribute" -> attributes.get(args[0]);
                case "setAttribute" -> {
                    if (args[1] == null) attributes.remove(args[0]);
                    else attributes.put((String) args[0], args[1]);
                    yield null;
                }
                case "removeAttribute" -> { attributes.remove(args[0]); yield null; }
                case "getRequestDispatcher" -> dispatcher((String) args[0]);
                default -> throw new AssertionError("Unexpected request call: " + method.getName());
            });
        response = (HttpServletResponse) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{HttpServletResponse.class}, (proxy, method, args) -> switch (method.getName()) {
                case "isCommitted" -> committed;
                case "resetBuffer" -> {
                    if (committed) throw new IllegalStateException("Response committed");
                    writer.flush(); output.reset(); resets++; yield null;
                }
                case "getOutputStream" -> stream;
                case "getWriter" -> writer;
                case "setStatus" -> { status = (Integer) args[0]; yield null; }
                case "getStatus" -> status;
                case "setContentType" -> { contentType = (String) args[0]; yield null; }
                case "getContentType" -> contentType;
                case "setHeader" -> { headers.put((String) args[0], (String) args[1]); yield null; }
                case "containsHeader" -> headers.containsKey(args[0]);
                case "flushBuffer" -> { writer.flush(); committed = true; yield null; }
                default -> throw new AssertionError("Unexpected response call: " + method.getName());
            });
    }

    private RequestDispatcher dispatcher(String path) {
        return new RequestDispatcher() {
            @Override public void forward(ServletRequest req, ServletResponse resp) {
                if (req != request || resp != response) throw new AssertionError("Exchange identity changed");
                forwards++; forwardedPath = path;
                forwardedAttributes = new HashMap<>(attributes);
            }
            @Override public void include(ServletRequest req, ServletResponse resp) {
                throw new AssertionError("Expected forward, not include");
            }
        };
    }

    String body() { writer.flush(); return output.toString(StandardCharsets.UTF_8); }
}
