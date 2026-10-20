package org.springframework.boot;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.Test;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.core.env.Environment;

import static org.junit.Assert.*;

public class SpringApplicationTest {
    private static int destructions;
    private static final IllegalStateException startupFailure = new IllegalStateException("startup failed");

    @Test
    public void runReturnsContextAndManualCloseDestroysBeanOnce() {
        destructions = 0;
        ConfigurableApplicationContext context = SpringApplication.run(HealthyConfig.class,
            "--spring.main.web-application-type=none");
        assertNotNull(context.getBean(Resource.class));
        assertEquals(0, destructions);
        context.close();
        context.close();
        assertEquals(1, destructions);
    }

    @Test
    public void failedRunReleasesCreatedBeanAndRetainsOriginalCause() {
        destructions = 0;
        RuntimeException failure = assertThrows(RuntimeException.class,
            () -> SpringApplication.run(FailingConfig.class, "--spring.main.web-application-type=none"));
        Throwable rootCause = failure;
        while (rootCause.getCause() != null) rootCause = rootCause.getCause();
        assertSame(startupFailure, rootCause);
        assertEquals(1, destructions);
    }

    @Test
    public void loadedEnvironmentIsAvailableDuringBeanInitializationAndAfterRun() {
        String key = "tinyboot.test.environment.port";
        String previous = System.getProperty(key);
        System.setProperty(key, "8080");
        ConfigurableApplicationContext context = null;
        try {
            context = SpringApplication.run(EnvironmentConfig.class, "--" + key + "=9090",
                "--spring.main.web-application-type=none");
            EnvironmentObserver observer = context.getBean(EnvironmentObserver.class);
            assertSame(context.getEnvironment(), observer.environment);
            assertEquals(9090, observer.portDuringInitialization);
            assertEquals(Integer.valueOf(9090), context.getEnvironment().getProperty(key, Integer.class));
            assertEquals("fallback", context.getEnvironment().getProperty("tinyboot.test.missing", "fallback"));
        } finally {
            if (context != null) context.close();
            if (previous == null) System.clearProperty(key);
            else System.setProperty(key, previous);
        }
    }

    @Test
    public void jvmExitClosesContextThroughRegisteredHook() throws Exception {
        assertSubprocessShutdown("exit");
    }

    @Test
    public void manualCloseBeforeJvmExitDoesNotRepeatLifecycleCallbacks() throws Exception {
        assertSubprocessShutdown("manual");
    }

    private void assertSubprocessShutdown(String mode) throws Exception {
        Path events = Files.createTempFile("tinyboot-shutdown-events", ".txt");
        Path output = Files.createTempFile("tinyboot-shutdown-output", ".txt");
        Process process = null;
        try {
            String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            String classpath = System.getProperty("surefire.test.class.path",
                System.getProperty("java.class.path"));
            process = new ProcessBuilder(java, "-Xms16m", "-Xmx128m", "-Dfile.encoding=UTF-8", "-cp", classpath,
                ShutdownProcess.class.getName(), events.toString(), mode)
                .redirectErrorStream(true).redirectOutput(output.toFile()).start();
            assertTrue("Shutdown subprocess timed out", process.waitFor(20, TimeUnit.SECONDS));
            // Windows console diagnostics may use the native encoding even when file.encoding is UTF-8.
            String diagnostics = new String(Files.readAllBytes(output), StandardCharsets.UTF_8);
            assertEquals(diagnostics, 0, process.exitValue());
            assertEquals(List.of("close", "destroy"), Files.readAllLines(events));
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
            }
            Files.deleteIfExists(events);
            Files.deleteIfExists(output);
        }
    }

    public static class HealthyConfig {
        @Bean public Resource resource() { return new Resource(); }
    }

    public static class EnvironmentConfig {
        @Bean public EnvironmentObserver observer() { return new EnvironmentObserver(); }
    }

    public static class EnvironmentObserver implements ApplicationContextAware, InitializingBean {
        private Environment environment;
        private int portDuringInitialization;

        @Override
        public void setApplicationContext(ApplicationContext context) {
            environment = context.getEnvironment();
        }

        @Override
        public void afterPropertiesSet() {
            portDuringInitialization = environment.getProperty("tinyboot.test.environment.port", Integer.class);
        }
    }

    public static class Resource implements DisposableBean {
        @Override public void destroy() { destructions++; }
    }

    public static class FailingConfig {
        @Bean public Resource resource() { return new Resource(); }
        @Bean public String failingValue(Resource resource) { throw startupFailure; }
    }

    public static class ShutdownProcess {
        private static Path events;

        public static void main(String[] args) {
            events = Path.of(args[0]);
            ConfigurableApplicationContext context = SpringApplication.run(ShutdownConfig.class, "--server.port=0");
            context.registerShutdownHook();
            context.registerShutdownHook();
            if ("manual".equals(args[1])) context.close();
            else System.exit(0);
        }

        private static void record(String event) {
            try {
                Files.writeString(events, event + "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            } catch (java.io.IOException failure) {
                throw new IllegalStateException(failure);
            }
        }
    }

    @Import(SpringApplicationWebIntegrationTest.WebConfig.class)
    public static class ShutdownConfig {
        @Bean public ShutdownResource resource() { return new ShutdownResource(); }
        @Bean public CloseListener listener() { return new CloseListener(); }
    }

    public static class ShutdownResource implements DisposableBean {
        @Override public void destroy() { ShutdownProcess.record("destroy"); }
    }

    public static class CloseListener implements ApplicationListener<ContextClosedEvent> {
        @Override public void onApplicationEvent(ContextClosedEvent event) { ShutdownProcess.record("close"); }
    }
}
