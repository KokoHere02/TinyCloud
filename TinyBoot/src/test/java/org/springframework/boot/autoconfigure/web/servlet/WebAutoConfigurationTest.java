package org.springframework.boot.autoconfigure.web.servlet;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

import jakarta.servlet.Servlet;
import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.AutoConfigurationLoader;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.web.server.ServletWebServerFactory;
import org.springframework.boot.web.server.WebServer;
import org.springframework.boot.web.server.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.web.method.DefaultHandlerExceptionResolver;
import org.springframework.web.method.ExceptionHandlerExceptionResolver;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.mvc.OptionsHandlerAdapter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.junit.Assert.*;

/** Tests real discovery separately from direct imports so resource errors do not hide component behavior. */
public class WebAutoConfigurationTest {
    private static final IllegalStateException startFailure = new IllegalStateException("test server startup failed");

    @Before
    public void reset() {
        ResourceProbe.latest = null;
        FakeFactory.latest = null;
        FakeServer.latest = null;
    }

    @Test
    public void importsResourceListsActualWebConfigurationNames() {
        List<String> names = new AutoConfigurationLoader().load(getClass().getClassLoader());
        for (Class<?> type : new Class<?>[]{WebMvcAutoConfiguration.class,
                DispatcherServletAutoConfiguration.class, ServletWebServerFactoryAutoConfiguration.class}) {
            assertTrue("Missing actual configuration name in imports resource: " + type.getName(),
                names.contains(type.getName()));
        }
    }

    @Test
    public void enableAutoConfigurationStartsHttpWithOnlyScannedControllers() throws Exception {
        ServletWebServerApplicationContext context = run(DiscoveredApplication.class);
        try {
            assertEquals(200, request(context, "GET", "/auto/hello").statusCode());
            assertDefaultBeans(context);
        } finally {
            context.close();
        }
    }

    @Test
    public void directImportsRegisterAllDefaultsOnceAndServeRealHttp() throws Exception {
        ServletWebServerApplicationContext context = run(DirectApplication.class);
        try {
            assertDefaultBeans(context);
            HttpResponse<String> response = request(context, "GET", "/auto/hello");
            assertEquals(200, response.statusCode());
            assertTrue(response.body().contains("automatic MVC"));
            assertTrue(context.getWebServer().getPort() > 0);
        } finally {
            context.close();
        }
    }

    @Test
    public void defaultsHandleHeadOptionsNotFoundWrongMethodAndBadParameters() throws Exception {
        ServletWebServerApplicationContext context = run(DirectApplication.class);
        try {
            HttpResponse<String> head = request(context, "HEAD", "/auto/hello");
            assertEquals(200, head.statusCode());
            assertEquals("", head.body());
            HttpResponse<String> options = request(context, "OPTIONS", "/auto/hello");
            assertEquals(200, options.statusCode());
            assertTrue(options.headers().firstValue("Allow").orElse("").contains("GET"));
            assertTrue(options.headers().firstValue("Allow").orElse("").contains("HEAD"));
            assertEquals(404, request(context, "GET", "/auto/missing").statusCode());
            assertEquals(405, request(context, "POST", "/auto/hello").statusCode());
            assertEquals(400, request(context, "GET", "/auto/number?value=invalid").statusCode());
            assertEquals(400, request(context, "GET", "/auto/number").statusCode());
        } finally {
            context.close();
        }
    }

    @Test
    public void defaultExceptionResolverDiscoversLocalHandlersAndControllerAdvice() throws Exception {
        ServletWebServerApplicationContext context = run(DirectApplication.class);
        try {
            HttpResponse<String> local = request(context, "GET", "/auto/local");
            assertEquals(409, local.statusCode());
            assertTrue(local.body().contains("local"));
            HttpResponse<String> advice = request(context, "GET", "/auto/global");
            assertEquals(422, advice.statusCode());
            assertTrue(advice.body().contains("advice"));
        } finally {
            context.close();
        }
    }

    @Test
    public void nonWebModeSkipsAllThreeConfigurationsAndTheirInfrastructureBeans() {
        ConfigurableApplicationContext context = SpringApplication.run(DirectApplication.class,
            "--spring.main.web-application-type=none");
        try {
            assertFalse(context instanceof ServletWebServerApplicationContext);
            for (Class<?> type : new Class<?>[]{WebMvcAutoConfiguration.class,
                    DispatcherServletAutoConfiguration.class, ServletWebServerFactoryAutoConfiguration.class,
                    DispatcherServlet.class, ServletWebServerFactory.class, RequestMappingHandlerMapping.class,
                    RequestMappingHandlerAdapter.class, OptionsHandlerAdapter.class,
                    ExceptionHandlerExceptionResolver.class, DefaultHandlerExceptionResolver.class}) {
                assertTrue(type.getName(), context.getBeansOfType(type).isEmpty());
            }
        } finally {
            context.close();
        }
    }

    @Test
    public void userFactoryIsUsedAndDefaultFactoryBacksOff() {
        ServletWebServerApplicationContext context = run(CustomFactoryApplication.class);
        FakeFactory factory = context.getBean(FakeFactory.class);
        try {
            assertEquals(1, context.getBeansOfType(ServletWebServerFactory.class).size());
            assertFalse(context.containsBean("servletWebServerFactory"));
            assertSame(context.getBean(DispatcherServlet.class), factory.servlet);
            assertEquals(1, factory.calls);
            assertSame(factory.server, context.getWebServer());
            assertEquals(1, factory.server.starts);
        } finally {
            context.close();
            context.close();
        }
        assertEquals(1, factory.server.stops);
    }

    @Test
    public void userServletMappingAndAdapterReplaceOnlyCorrespondingDefaults() {
        ServletWebServerApplicationContext context = run(CustomMvcApplication.class);
        try {
            assertEquals(1, context.getBeansOfType(DispatcherServlet.class).size());
            assertSame(context.getBean("userServlet"), FakeFactory.latest.servlet);
            assertFalse(context.containsBean("dispatcherServlet"));
            assertFalse(context.containsBean("requestMappingHandlerMapping"));
            assertFalse(context.containsBean("requestMappingHandlerAdapter"));
            assertEquals(1, context.getBeansOfType(RequestMappingHandlerMapping.class).size());
            assertEquals(1, context.getBeansOfType(RequestMappingHandlerAdapter.class).size());
            assertEquals(1, context.getBeansOfType(OptionsHandlerAdapter.class).size());
            assertEquals(1, context.getBeansOfType(ExceptionHandlerExceptionResolver.class).size());
            assertEquals(1, context.getBeansOfType(DefaultHandlerExceptionResolver.class).size());
        } finally {
            context.close();
        }
    }

    @Test
    public void portPropertyIsAppliedAndCloseReleasesPortBeforeDestroyingBeans() throws Exception {
        int port;
        try (ServerSocket allocation = new ServerSocket(0)) { port = allocation.getLocalPort(); }
        ServletWebServerApplicationContext context = (ServletWebServerApplicationContext)
            SpringApplication.run(TrackedApplication.class, "--server.port=" + port);
        ResourceProbe probe = context.getBean(ResourceProbe.class);
        try {
            assertEquals(port, context.getWebServer().getPort());
            probe.port = port;
            assertEquals(200, request(context, "GET", "/auto/hello").statusCode());
        } finally {
            context.close();
            context.close();
        }
        assertEquals(1, probe.destructions);
        assertTrue(probe.portReleasedDuringDestroy);
        try (ServerSocket rebound = new ServerSocket(port)) { assertEquals(port, rebound.getLocalPort()); }
    }

    @Test
    public void occupiedPortFailsAndDestroysApplicationBeans() throws Exception {
        try (ServerSocket occupied = new ServerSocket(0)) {
            IllegalStateException failure = assertThrows(IllegalStateException.class, () ->
                SpringApplication.run(TrackedApplication.class, "--server.port=" + occupied.getLocalPort()));
            assertTrue(failure.getMessage().contains("connector failed to start"));
            assertNotNull(ResourceProbe.latest);
            assertEquals(1, ResourceProbe.latest.destructions);
            assertFalse(occupied.isClosed());
        }
    }

    @Test
    public void failedCustomServerIsStoppedBeforeBeansAreDestroyedAndOriginalFailureIsRetained() {
        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> run(FailingServerApplication.class));
        assertSame(startFailure, failure);
        assertEquals(1, FakeServer.latest.starts);
        assertEquals(1, FakeServer.latest.stops);
        assertEquals(1, ResourceProbe.latest.destructions);
        assertTrue(ResourceProbe.latest.serverStoppedDuringDestroy);
    }

    @Test
    public void multipleUserFactoriesAreRejectedAndApplicationBeansAreDestroyed() {
        BeansException failure = assertThrows(BeansException.class,
            () -> run(MultipleFactoriesApplication.class));
        assertTrue(failure.getMessage().contains("found 2"));
        assertEquals(1, ResourceProbe.latest.destructions);
        assertEquals(0, FakeFactory.latest.calls);
    }

    @Test
    public void missingFactoryIsRejectedAndApplicationBeansAreDestroyed() {
        BeansException failure = assertThrows(BeansException.class,
            () -> run(MissingFactoryApplication.class));
        assertTrue(failure.getMessage().contains(ServletWebServerFactory.class.getName()));
        assertTrue(failure.getMessage().contains("found 0"));
        assertEquals(1, ResourceProbe.latest.destructions);
    }

    @Test
    public void absentTomcatSkipsDefaultFactoryAndStillAllowsCustomFactory() {
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        ClassLoader withoutTomcat = new ClassLoader(original) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.equals("org.apache.catalina.startup.Tomcat")) throw new ClassNotFoundException(name);
                return super.loadClass(name, resolve);
            }
        };
        try {
            Thread.currentThread().setContextClassLoader(withoutTomcat);
            ServletWebServerApplicationContext context = run(CustomFactoryApplication.class);
            try {
                assertFalse(context.containsBean("servletWebServerFactoryAutoConfiguration"));
                assertFalse(context.containsBean("servletWebServerFactory"));
                assertSame(FakeFactory.latest, context.getBean(ServletWebServerFactory.class));
            } finally {
                context.close();
            }
        } finally {
            Thread.currentThread().setContextClassLoader(original);
        }
    }

    private ServletWebServerApplicationContext run(Class<?> application) {
        return (ServletWebServerApplicationContext) SpringApplication.run(application, "--server.port=0");
    }

    private HttpResponse<String> request(ServletWebServerApplicationContext context, String method, String path)
            throws Exception {
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build()) {
            return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"
                + context.getWebServer().getPort() + path)).timeout(Duration.ofSeconds(5))
                .method(method, HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    private void assertDefaultBeans(ConfigurableApplicationContext context) {
        for (Class<?> type : new Class<?>[]{DispatcherServlet.class, ServletWebServerFactory.class,
                RequestMappingHandlerMapping.class, RequestMappingHandlerAdapter.class,
                OptionsHandlerAdapter.class, ExceptionHandlerExceptionResolver.class,
                DefaultHandlerExceptionResolver.class}) {
            assertEquals(type.getName(), 1, context.getBeansOfType(type).size());
        }
        assertTrue(context.getBean(ServletWebServerFactory.class) instanceof TomcatServletWebServerFactory);
    }

    @EnableAutoConfiguration
    @ComponentScan("org.springframework.boot.testfixture.web")
    public static class DiscoveredApplication {}

    @Import({WebMvcAutoConfiguration.class, DispatcherServletAutoConfiguration.class,
        ServletWebServerFactoryAutoConfiguration.class})
    @ComponentScan("org.springframework.boot.testfixture.web")
    public static class DirectApplication {}

    @Import(DirectApplication.class)
    public static class CustomFactoryApplication {
        @Bean public FakeFactory userFactory() { return new FakeFactory(false); }
    }

    @Import(CustomFactoryApplication.class)
    public static class CustomMvcApplication implements ApplicationContextAware {
        private ConfigurableApplicationContext context;
        @Override public void setApplicationContext(ApplicationContext context) {
            this.context = (ConfigurableApplicationContext) context;
        }
        @Bean public DispatcherServlet userServlet() { return new DispatcherServlet(context); }
        @Bean public RequestMappingHandlerMapping userMapping() { return new RequestMappingHandlerMapping(); }
        @Bean public RequestMappingHandlerAdapter userAdapter() { return new RequestMappingHandlerAdapter(); }
    }

    @Import(DirectApplication.class)
    public static class TrackedApplication {
        @Bean public ResourceProbe resourceProbe() { return new ResourceProbe(); }
    }

    @Import(DirectApplication.class)
    public static class FailingServerApplication {
        @Bean public FakeFactory userFactory() { return new FakeFactory(true); }
        @Bean public ResourceProbe resourceProbe() { return new ResourceProbe(); }
    }

    @Import(CustomFactoryApplication.class)
    public static class MultipleFactoriesApplication {
        @Bean public FakeFactory secondFactory() { return new FakeFactory(false); }
        @Bean public ResourceProbe resourceProbe() { return new ResourceProbe(); }
    }

    @Import({WebMvcAutoConfiguration.class, DispatcherServletAutoConfiguration.class})
    public static class MissingFactoryApplication {
        @Bean public ResourceProbe resourceProbe() { return new ResourceProbe(); }
    }

    public static class FakeFactory implements ServletWebServerFactory {
        static FakeFactory latest;
        final FakeServer server;
        Servlet servlet;
        int calls;
        FakeFactory(boolean failStart) { latest = this; server = new FakeServer(failStart); }
        @Override public WebServer getWebServer(Servlet servlet) {
            this.servlet = servlet;
            calls++;
            return server;
        }
    }

    public static class FakeServer implements WebServer {
        static FakeServer latest;
        final boolean failStart;
        int starts;
        int stops;
        FakeServer(boolean failStart) { latest = this; this.failStart = failStart; }
        @Override public void start() { starts++; if (failStart) throw startFailure; }
        @Override public void stop() { stops++; }
        @Override public int getPort() { return 0; }
    }

    public static class ResourceProbe implements DisposableBean {
        static ResourceProbe latest;
        int port;
        int destructions;
        boolean portReleasedDuringDestroy;
        boolean serverStoppedDuringDestroy;
        public ResourceProbe() { latest = this; }
        @Override public void destroy() {
            destructions++;
            serverStoppedDuringDestroy = FakeServer.latest != null && FakeServer.latest.stops == 1;
            if (port > 0) {
                try (ServerSocket rebound = new ServerSocket(port)) {
                    portReleasedDuringDestroy = rebound.getLocalPort() == port;
                } catch (IOException failure) {
                    portReleasedDuringDestroy = false;
                }
            }
        }
    }
}
