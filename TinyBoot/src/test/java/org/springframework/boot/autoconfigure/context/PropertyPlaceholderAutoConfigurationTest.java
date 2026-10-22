package org.springframework.boot.autoconfigure.context;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.PropertyPlaceholderConfigurer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;

import static org.junit.Assert.*;

public class PropertyPlaceholderAutoConfigurationTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void bootInjectsPrivateNumericFieldsWithoutComponentScanning() {
        ConfigurableApplicationContext context = run(Application.class,
            "--server.port=9090", "--tinyboot.value.port=9191");
        try {
            Values values = context.getBean(Values.class);
            assertEquals(9090, values.serverPort);
            assertEquals(9191, values.valuePort);
            assertEquals("http://localhost:9090", values.url);
            assertEquals("fallback", values.label);
            assertEquals(1, context.getBeansOfType(PropertySourcesPlaceholderConfigurer.class).size());
            assertTrue(context.getBeansOfType(PropertyPlaceholderConfigurer.class).isEmpty());
            assertEquals(context.getEnvironment().getProperty("server.port", Integer.class).intValue(), values.serverPort);
        } finally {
            context.close();
        }
    }

    @Test
    public void commandLineOverridesSystemPropertiesAndApplicationFileForValueInjection() throws Exception {
        String old = System.getProperty("server.port");
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        URL properties = propertiesFile("application", "server.port=8080\n").toUri().toURL();
        System.setProperty("server.port", "8181");
        Thread.currentThread().setContextClassLoader(resourceLoader(original, "application.properties", properties));
        try {
            ConfigurableApplicationContext context = run(Application.class, "--server.port=9090");
            try {
                assertEquals(9090, context.getBean(Values.class).serverPort);
                assertEquals("9090", context.getEnvironment().getProperty("server.port"));
            } finally {
                context.close();
            }
            ConfigurableApplicationContext systemOnly = run(Application.class);
            try {
                assertEquals(8181, systemOnly.getBean(Values.class).serverPort);
            } finally {
                systemOnly.close();
            }
        } finally {
            Thread.currentThread().setContextClassLoader(original);
            if (old == null) System.clearProperty("server.port"); else System.setProperty("server.port", old);
        }
    }

    @Test
    public void applicationFileSuppliesMissingPropertyAndPreservesSpecialCharacters() throws Exception {
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        URL properties = propertiesFile("file-only", "tinyboot.value.port=8282\ntinyboot.value.label=$1\\\\cache\n")
            .toUri().toURL();
        Thread.currentThread().setContextClassLoader(resourceLoader(original, "application.properties", properties));
        try {
            ConfigurableApplicationContext context = run(Application.class, "--server.port=9090");
            try {
                assertEquals(8282, context.getBean(Values.class).valuePort);
                assertEquals("$1\\cache", context.getBean(Values.class).label);
            } finally {
                context.close();
            }
        } finally {
            Thread.currentThread().setContextClassLoader(original);
        }
    }

    @Test
    public void explicitEnvironmentConfigurerSuppressesDefaultAndRunsOnce() {
        ConfigurableApplicationContext context = run(CustomConfigurerApplication.class, "--server.port=9090");
        try {
            CountingConfigurer configurer = context.getBean(CountingConfigurer.class);
            assertEquals(1, configurer.calls);
            assertEquals(1, context.getBeansOfType(PropertySourcesPlaceholderConfigurer.class).size());
            assertFalse(context.containsBean("propertySourcesPlaceholderConfigurer"));
            assertEquals(9090, context.getBean(Values.class).serverPort);
        } finally {
            context.close();
        }
    }

    @Test
    public void explicitLegacyConfigurerSuppressesDefaultAndRetainsItsFileSemantics() throws Exception {
        URL properties = propertiesFile("legacy", "server.port=7070\n").toUri().toURL();
        String previousLocation = LegacyApplication.location;
        LegacyApplication.location = properties.toExternalForm();
        try {
            ConfigurableApplicationContext context = run(LegacyApplication.class, "--server.port=9090");
            try {
                assertEquals(7070, context.getBean(LegacyValue.class).port);
                assertEquals("9090", context.getEnvironment().getProperty("server.port"));
                assertTrue(context.getBeansOfType(PropertySourcesPlaceholderConfigurer.class).isEmpty());
                assertEquals(1, context.getBeansOfType(PropertyPlaceholderConfigurer.class).size());
            } finally {
                context.close();
            }
        } finally {
            LegacyApplication.location = previousLocation;
        }
    }

    @Test
    public void missingRequiredPropertyFailsStartupWithItsKey() {
        BeansException failure = assertThrows(BeansException.class, () -> run(MissingApplication.class));
        StringBuilder messages = new StringBuilder();
        for (Throwable current = failure; current != null; current = current.getCause()) {
            messages.append(current.getMessage());
        }
        assertTrue(messages.toString().contains("tinyboot.test.required.missing"));
    }

    @Test
    public void contextsDoNotShareInjectedValues() {
        ConfigurableApplicationContext first = run(Application.class, "--server.port=9001");
        ConfigurableApplicationContext second = null;
        try {
            second = run(Application.class, "--server.port=9002");
            assertEquals(9001, first.getBean(Values.class).serverPort);
            assertEquals(9002, second.getBean(Values.class).serverPort);
        } finally {
            if (second != null) second.close();
            first.close();
        }
    }

    private ConfigurableApplicationContext run(Class<?> application, String... extraArgs) {
        String[] args = new String[extraArgs.length + 1];
        args[0] = "--spring.main.web-application-type=none";
        System.arraycopy(extraArgs, 0, args, 1, extraArgs.length);
        return SpringApplication.run(application, args);
    }

    private Path propertiesFile(String name, String content) throws Exception {
        Path path = temporary.newFile(name + ".properties").toPath();
        Files.writeString(path, content, StandardCharsets.UTF_8);
        return path;
    }

    private ClassLoader resourceLoader(ClassLoader parent, String resourceName, URL resource) {
        return new ClassLoader(parent) {
            @Override public URL getResource(String name) {
                return resourceName.equals(name) ? resource : super.getResource(name);
            }
        };
    }

    @EnableAutoConfiguration
    public static class Application {
        @Bean public Values values() { return new Values(); }
    }
    public static class Values {
        @Value("${server.port:8080}") private int serverPort;
        @Value("${tinyboot.value.port:7171}") private int valuePort;
        @Value("http://localhost:${server.port:8080}") private String url;
        @Value("${tinyboot.value.label:fallback}") private String label;
    }
    @Import(Application.class)
    public static class CustomConfigurerApplication {
        @Bean public static CountingConfigurer customConfigurer() { return new CountingConfigurer(); }
    }
    public static class CountingConfigurer extends PropertySourcesPlaceholderConfigurer {
        private int calls;
        @Override public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
            calls++;
            super.postProcessBeanFactory(beanFactory);
        }
    }
    @EnableAutoConfiguration
    public static class LegacyApplication {
        private static String location;
        @Bean public static PropertyPlaceholderConfigurer legacyConfigurer() {
            return new PropertyPlaceholderConfigurer(location);
        }
        @Bean public LegacyValue legacyValue() { return new LegacyValue(); }
    }
    public static class LegacyValue { @Value("${server.port}") private int port; }
    @EnableAutoConfiguration
    public static class MissingApplication {
        @Bean public MissingValue missingValue() { return new MissingValue(); }
    }
    public static class MissingValue { @Value("${tinyboot.test.required.missing}") private String value; }
}
