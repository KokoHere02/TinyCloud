package org.springframework.context.annotation;

import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import static org.junit.Assert.*;

public class AnnotationConfigApplicationContextTest {
    private static int configurationCreations;
    private static int productCreations;

    @Before
    public void reset() {
        configurationCreations = 0;
        productCreations = 0;
    }

    @Test
    public void registrationDefersConfigurationAndBeanCreationUntilRefresh() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.register(ProductConfig.class);

        assertNull(context.getBeanFactory());
        assertEquals(0, configurationCreations);
        assertEquals(0, productCreations);

        context.refresh();
        try {
            assertEquals(1, configurationCreations);
            assertEquals(1, productCreations);
            assertTrue(context.getBean(Product.class).initialized);
        } finally {
            context.close();
        }
    }

    @Test
    public void repeatedRegistrationAccumulatesClassesWithoutDuplicatingBeans() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.register(ProductConfig.class);
        context.register(ProductConfig.class, OtherConfig.class);
        context.refresh();
        try {
            assertEquals(1, configurationCreations);
            assertEquals(1, productCreations);
            assertSame(context.getBean(Product.class), context.getBean("product"));
            assertEquals("other", context.getBean("otherValue"));
        } finally {
            context.close();
        }
    }

    @Test
    public void existingArrayConstructorStillRefreshesImmediately() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(
            new Class<?>[]{ProductConfig.class, OtherConfig.class});
        try {
            assertEquals(1, configurationCreations);
            assertEquals(1, productCreations);
            assertTrue(context.getBean(Product.class).initialized);
            assertEquals("other", context.getBean("otherValue"));
        } finally {
            context.close();
        }
    }

    @Test
    public void unrefreshedContextProvidesDefaultEnvironment() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        assertNotNull(context.getEnvironment());
        assertEquals("fallback", context.getEnvironment().getProperty("missing", "fallback"));
        context.close();
    }

    @Test
    public void refreshPreservesConfiguredEnvironmentAndActiveContextRejectsReplacement() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource(
            "test", java.util.Map.of("server.port", "9090")));
        context.setEnvironment(environment);
        context.register(ProductConfig.class);
        context.refresh();
        try {
            assertSame(environment, context.getEnvironment());
            assertEquals(Integer.valueOf(9090), context.getEnvironment().getProperty("server.port", Integer.class));
            assertThrows(IllegalStateException.class,
                () -> context.setEnvironment(new StandardEnvironment()));
            assertSame(environment, context.getEnvironment());
        } finally {
            context.close();
        }
    }

    @Test
    public void nullEnvironmentIsRejectedWithoutReplacingDefault() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        Environment original = context.getEnvironment();
        assertThrows(NullPointerException.class, () -> context.setEnvironment(null));
        assertSame(original, context.getEnvironment());
        context.close();
    }

    @Configuration
    public static class ProductConfig {
        public ProductConfig() { configurationCreations++; }

        @Bean
        public Product product() {
            productCreations++;
            return new Product();
        }
    }

    public static class Product implements InitializingBean {
        private boolean initialized;

        @Override
        public void afterPropertiesSet() { initialized = true; }
    }

    @Configuration
    public static class OtherConfig {
        @Bean
        public String otherValue() { return "other"; }
    }
}
