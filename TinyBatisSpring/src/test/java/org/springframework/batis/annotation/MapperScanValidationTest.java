package org.springframework.batis.annotation;

import org.junit.Test;
import org.springframework.batis.testfixture.MapperFixtures.UserMapper;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.ConfigurationClassParser;
import org.springframework.context.support.AbstractRefreshableApplicationContext;

import static org.junit.Assert.*;

public class MapperScanValidationTest {
    @Test
    public void emptyAndWhitespaceFactoryReferencesFailDuringImportParsing() {
        for (Class<?> configuration : new Class<?>[]{EmptyFactoryConfig.class, BlankFactoryConfig.class}) {
            DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
            BeansException error = assertThrows(BeansException.class,
                () -> new ConfigurationClassParser().process(configuration, registry));
            assertEquals("sqlSessionFactoryRef must not be blank", error.getMessage());
            assertEquals(0, registry.getBeanDefinitionsName().length);
        }
    }

    @Test
    public void invalidAnnotationFactoryReferenceStopsContextRefresh() {
        assertRefreshRejected(BlankFactoryConfig.class, "sqlSessionFactoryRef must not be blank");
    }

    @Test
    public void blankAnnotationPackageStopsRefreshBeforeMapperOrOrdinaryBeanCreation() {
        assertRefreshRejected(BlankPackageConfig.class, "Property 'basePackages' must not contain blank packages");
    }

    private void assertRefreshRejected(Class<?> configuration, String message) {
        ValidationContext context = new ValidationContext(configuration);
        BeansException error = assertThrows(BeansException.class, context::refresh);
        assertEquals(message, error.getMessage());
        DefaultListableBeanFactory registry = context.getBeanFactory();
        assertFalse(registry.containsBeanDefinition(UserMapper.class.getName()));
        assertNull(registry.getSingleton("ordinaryBean", false));
    }

    @MapperScan(sqlSessionFactoryRef = "")
    public static class EmptyFactoryConfig {}

    @MapperScan(sqlSessionFactoryRef = " \t ")
    public static class BlankFactoryConfig {}

    @MapperScan(basePackages = {"org.springframework.batis.testfixture", " "})
    public static class BlankPackageConfig {}

    public static class OrdinaryBean {}

    private static class ValidationContext extends AbstractRefreshableApplicationContext {
        private final Class<?> configuration;
        ValidationContext(Class<?> configuration) { this.configuration = configuration; }
        @Override
        protected void loadBeanDefinitions(DefaultListableBeanFactory registry) {
            registry.registerBeanDefinition("configuration", new BeanDefinition(configuration));
            registry.registerBeanDefinition("ordinaryBean", new BeanDefinition(OrdinaryBean.class));
        }
    }
}
