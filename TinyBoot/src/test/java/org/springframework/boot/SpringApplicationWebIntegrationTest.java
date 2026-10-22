package org.springframework.boot;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.ServletWebServerFactoryAutoConfiguration;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Controller;
import org.springframework.web.annotations.RequestMapping;
import org.springframework.web.annotations.ResponseBody;
import org.springframework.web.method.DefaultHandlerExceptionResolver;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.junit.Assert.*;

public class SpringApplicationWebIntegrationTest {
    private static final AtomicInteger destructions = new AtomicInteger();

    @Test
    public void httpUsesBootBeansAndCloseReleasesPortBeforeBeanDestruction() throws Exception {
        ServletWebServerApplicationContext context = (ServletWebServerApplicationContext)
            SpringApplication.run(WebConfig.class, "--server.port=0");
        int port = context.getWebServer().getPort();
        GreetingService service = context.getBean(GreetingService.class);
        service.port = port;
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build()) {
            assertTrue(port > 0);
            HttpResponse<String> response = client.send(HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + port + "/hello"))
                .timeout(Duration.ofSeconds(3)).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            assertTrue(response.body().contains("Hello TinyBoot"));
            assertEquals(1, service.calls);
        } finally {
            context.close();
        }
        context.close();
        assertEquals(1, service.destroyCalls);
        assertTrue("Server must stop before application beans are destroyed", service.portClosedDuringDestroy);
        assertPortCanBind(port);
    }

    @Test
    public void occupiedPortFailsRunAndReleasesApplicationBeans() throws Exception {
        destructions.set(0);
        try (ServerSocket occupied = new ServerSocket(0)) {
            IllegalStateException failure = assertThrows(IllegalStateException.class, () ->
                SpringApplication.run(TrackedWebConfig.class, "--server.port=" + occupied.getLocalPort()));
            assertTrue(failure.getMessage().contains("connector failed to start"));
            assertEquals(1, destructions.get());
            assertFalse(occupied.isClosed());
        }
    }

    @Test
    public void missingMvcInfrastructureFailsRunAndReleasesPortAndBeans() throws Exception {
        destructions.set(0);
        int port;
        try (ServerSocket allocation = new ServerSocket(0)) { port = allocation.getLocalPort(); }
        IllegalStateException failure = assertThrows(IllegalStateException.class, () ->
            SpringApplication.run(MissingMvcConfig.class, "--server.port=" + port));
        assertTrue(failure.getMessage().contains("context failed to start"));
        assertEquals(1, destructions.get());
        assertPortCanBind(port);
    }

    private static void assertPortCanBind(int port) throws IOException {
        try (ServerSocket socket = new ServerSocket()) {
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress("127.0.0.1", port));
        }
    }

    @EnableAutoConfiguration
    public static class WebConfig {
        @Bean public RequestMappingHandlerMapping handlerMapping() { return new RequestMappingHandlerMapping(); }
        @Bean public RequestMappingHandlerAdapter handlerAdapter() { return new RequestMappingHandlerAdapter(); }
        @Bean public DefaultHandlerExceptionResolver exceptionResolver() { return new DefaultHandlerExceptionResolver(); }
        @Bean public GreetingService greetingService() { return new GreetingService(); }
        @Bean public HelloController helloController(GreetingService service) { return new HelloController(service); }
    }

    public static class GreetingService implements DisposableBean {
        private int calls;
        private int destroyCalls;
        private int port;
        private boolean portClosedDuringDestroy;

        @Override
        public void destroy() {
            destroyCalls++;
            if (port > 0) {
                try (Socket socket = new Socket()) {
                    socket.connect(new InetSocketAddress("127.0.0.1", port), 500);
                } catch (IOException expected) {
                    portClosedDuringDestroy = true;
                }
            }
        }
    }

    @Controller
    public static class HelloController {
        private final GreetingService service;
        public HelloController(GreetingService service) { this.service = service; }
        @ResponseBody
        @RequestMapping("/hello")
        public Map<String, String> hello() {
            service.calls++;
            return Map.of("message", "Hello TinyBoot");
        }
    }

    @Import(WebConfig.class)
    public static class TrackedWebConfig {
        @Bean public TrackedResource trackedResource() { return new TrackedResource(); }
    }

    // Supply server/servlet explicitly while intentionally omitting MVC defaults.
    @Import({DispatcherServletAutoConfiguration.class, ServletWebServerFactoryAutoConfiguration.class})
    public static class MissingMvcConfig {
        @Bean public TrackedResource trackedResource() { return new TrackedResource(); }
    }

    public static class TrackedResource implements DisposableBean {
        @Override public void destroy() { destructions.incrementAndGet(); }
    }
}
