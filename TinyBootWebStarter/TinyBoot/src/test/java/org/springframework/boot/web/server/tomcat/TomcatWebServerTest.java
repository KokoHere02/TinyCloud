package org.springframework.boot.web.server.tomcat;

import java.util.concurrent.atomic.AtomicInteger;

import org.apache.catalina.LifecycleException;
import org.apache.catalina.startup.Tomcat;
import org.junit.Test;

import static org.junit.Assert.*;

public class TomcatWebServerTest {
    @Test
    public void stopFailureStillDestroysTomcatAndRepeatedStopIsSafe() {
        AtomicInteger stops = new AtomicInteger();
        AtomicInteger destroys = new AtomicInteger();
        LifecycleException stopFailure = new LifecycleException("stop failed");
        Tomcat tomcat = new Tomcat() {
            @Override public void stop() throws LifecycleException {
                stops.incrementAndGet();
                throw stopFailure;
            }
            @Override public void destroy() { destroys.incrementAndGet(); }
        };
        TomcatWebServer server = new TomcatWebServer(tomcat);
        assertSame(stopFailure, assertThrows(IllegalStateException.class, server::stop).getCause());
        server.stop();
        assertEquals(1, stops.get());
        assertEquals(1, destroys.get());
    }

    @Test
    public void stopAndDestroyFailuresAreBothRetained() {
        LifecycleException stopFailure = new LifecycleException("stop failed");
        LifecycleException destroyFailure = new LifecycleException("destroy failed");
        Tomcat tomcat = new Tomcat() {
            @Override public void stop() throws LifecycleException { throw stopFailure; }
            @Override public void destroy() throws LifecycleException { throw destroyFailure; }
        };
        IllegalStateException failure = assertThrows(IllegalStateException.class,
            new TomcatWebServer(tomcat)::stop);
        assertSame(stopFailure, failure.getCause());
        assertArrayEquals(new Throwable[]{destroyFailure}, stopFailure.getSuppressed());
    }

    @Test
    public void startupFailureCleansUpAndRemainsPrimaryWhenStopAlsoFails() {
        LifecycleException startupFailure = new LifecycleException("startup failed");
        AtomicInteger destroys = new AtomicInteger();
        Tomcat tomcat = new Tomcat() {
            @Override public void start() throws LifecycleException { throw startupFailure; }
            @Override public void stop() throws LifecycleException { throw new LifecycleException("stop failed"); }
            @Override public void destroy() { destroys.incrementAndGet(); }
        };
        IllegalStateException failure = assertThrows(IllegalStateException.class,
            new TomcatWebServer(tomcat)::start);
        assertSame(startupFailure, failure.getCause());
        assertEquals(1, failure.getSuppressed().length);
        assertEquals(1, destroys.get());
    }
}
