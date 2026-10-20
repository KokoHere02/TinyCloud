package org.springframework.boot.web.servlet.context;

import org.junit.Test;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.web.server.WebServer;
import org.springframework.context.annotation.Bean;

import static org.junit.Assert.*;

public class ServletWebServerApplicationContextTest {
    @Test
    public void stopFailureStillDestroysApplicationBeans() {
        ServletWebServerApplicationContext context = new ServletWebServerApplicationContext();
        context.register(Config.class);
        context.refresh();
        Resource resource = context.getBean(Resource.class);
        IllegalStateException stopFailure = new IllegalStateException("stop failed");
        context.setWebServer(new WebServer() {
            @Override public void start() {}
            @Override public void stop() { throw stopFailure; }
            @Override public int getPort() { return -1; }
        });
        assertSame(stopFailure, assertThrows(IllegalStateException.class, context::close));
        assertTrue(resource.destroyed);
        context.close();
    }

    public static class Config {
        @Bean public Resource resource() { return new Resource(); }
    }

    public static class Resource implements DisposableBean {
        private boolean destroyed;
        @Override public void destroy() { destroyed = true; }
    }
}
