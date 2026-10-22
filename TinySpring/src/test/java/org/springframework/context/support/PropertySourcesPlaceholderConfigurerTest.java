package org.springframework.context.support;

import java.util.Map;

import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanReference;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import static org.junit.Assert.*;

public class PropertySourcesPlaceholderConfigurerTest {
    @Test
    public void resolvesDefinitionStringsAndRegistersResolverWithoutCreatingBusinessBeans() {
        AnnotationConfigApplicationContext context = configuredContext(Map.of("port", "9090"));
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        BeanDefinition definition = new BeanDefinition(Object.class);
        BeanReference reference = new BeanReference("dependency");
        definition.getPropertyValues().addPropertyValue(new PropertyValue("url", "http://localhost:${port}"));
        definition.getPropertyValues().addPropertyValue(new PropertyValue("reference", reference));
        definition.getPropertyValues().addPropertyValue(new PropertyValue("number", 7));
        registry.registerBeanDefinition("business", definition);
        PropertySourcesPlaceholderConfigurer configurer = new PropertySourcesPlaceholderConfigurer();
        configurer.setApplicationContext(context);
        configurer.postProcessBeanFactory(registry);
        assertEquals("http://localhost:9090", definition.getPropertyValues().getPropertyValueList().get(0).getValue());
        assertSame(reference, definition.getPropertyValues().getPropertyValueList().get(1).getValue());
        assertEquals(7, definition.getPropertyValues().getPropertyValueList().get(2).getValue());
        assertEquals("9090", registry.resoleEmbeddedValue("${port}"));
        assertNull(registry.getSingleton("business", false));
        context.close();
    }

    @Test
    public void beanMethodsWithoutScanningInjectPrivateFieldsBeforeInitialization() {
        AnnotationConfigApplicationContext context = configuredContext(Map.of("port", "9090"));
        context.register(Config.class);
        try {
            context.refresh();
            Values values = context.getBean(Values.class);
            assertEquals(9090, values.port);
            assertEquals(9090L, values.longPort);
            assertEquals("http://localhost:9090", values.url);
            assertEquals(9090, values.portDuringInitialization);
            assertEquals(9090, context.getBean(Config.class).configurationPort);
        } finally {
            context.close();
        }
    }

    @Test
    public void listenerCreatedBeforeFinishInitializationReceivesConvertedValue() {
        AnnotationConfigApplicationContext context = configuredContext(Map.of("port", "9090"));
        context.register(Config.class);
        try {
            context.refresh();
            assertEquals(9090, context.getBean(ValueListener.class).observedPort);
        } finally {
            context.close();
        }
    }

    @Test
    public void missingRequiredValueFailsRefresh() {
        AnnotationConfigApplicationContext context = configuredContext(Map.of());
        context.register(Config.class);
        try {
            BeansException failure = assertThrows(BeansException.class, context::refresh);
            assertTrue(causeMessages(failure).contains("port"));
        } finally {
            context.close();
        }
    }

    @Test
    public void invalidNumericValueFailsInsteadOfLeavingDefaultZero() {
        AnnotationConfigApplicationContext context = configuredContext(Map.of("port", "invalid"));
        context.register(Config.class);
        try {
            BeansException failure = assertThrows(BeansException.class, context::refresh);
            assertTrue(causeMessages(failure).contains("invalid"));
        } finally {
            context.close();
        }
    }

    private AnnotationConfigApplicationContext configuredContext(Map<String, Object> properties) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test", properties));
        context.setEnvironment(environment);
        return context;
    }

    private String causeMessages(Throwable failure) {
        StringBuilder messages = new StringBuilder();
        for (Throwable current = failure; current != null; current = current.getCause()) {
            messages.append(current.getMessage()).append('\n');
        }
        return messages.toString();
    }

    public static class Config {
        @Value("${port}") private int configurationPort;
        @Bean public static PropertySourcesPlaceholderConfigurer placeholders() {
            return new PropertySourcesPlaceholderConfigurer();
        }
        @Bean public Values values() { return new Values(); }
        @Bean public ValueListener listener() { return new ValueListener(); }
    }

    public static class Values implements InitializingBean {
        @Value("${port}") private int port;
        @Value("${port}") private long longPort;
        @Value("http://localhost:${port}") private String url;
        private int portDuringInitialization;
        @Override public void afterPropertiesSet() { portDuringInitialization = port; }
    }

    public static class ValueListener implements ApplicationListener<ContextRefreshedEvent> {
        @Value("${port}") private int port;
        private int observedPort;
        @Override public void onApplicationEvent(ContextRefreshedEvent event) { observedPort = port; }
    }
}
