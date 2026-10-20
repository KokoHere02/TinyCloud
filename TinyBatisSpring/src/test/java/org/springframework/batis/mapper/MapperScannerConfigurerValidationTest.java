package org.springframework.batis.mapper;

import org.junit.Test;
import org.springframework.batis.testfixture.MapperFixtures.UserMapper;
import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.factory.config.BeanReference;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import static org.junit.Assert.*;

public class MapperScannerConfigurerValidationTest {
    private static final String PACKAGE = "org.springframework.batis.testfixture";

    @Test
    public void missingAndEmptyPackageArraysFailBeforeScanning() {
        for (String[] packages : new String[][]{null, new String[0]}) {
            MapperScannerConfigurer scanner = new MapperScannerConfigurer();
            scanner.setBasePackages(packages);
            assertRejected(scanner, "Property 'basePackages' is required");
        }
    }

    @Test
    public void nullEmptyAndWhitespaceEntriesFailBeforeAnyValidPackageIsScanned() {
        for (String invalid : new String[]{null, "", " ", "\t\n"}) {
            MapperScannerConfigurer scanner = new MapperScannerConfigurer();
            scanner.setBasePackages(new String[]{PACKAGE, invalid});
            assertRejected(scanner, "Property 'basePackages' must not contain blank packages");
        }
    }

    @Test
    public void missingAndBlankFactoryNamesFailBeforeScanning() {
        for (String invalid : new String[]{null, "", " ", "\t\n"}) {
            MapperScannerConfigurer scanner = new MapperScannerConfigurer();
            scanner.setBasePackages(new String[]{PACKAGE});
            scanner.setSqlSessionFactoryBeanName(invalid);
            assertRejected(scanner, "Property 'sqlSessionFactoryBeanName' must not be blank");
        }
    }

    @Test
    public void validConfigurationPreservesDefaultAndExplicitFactoryReferences() {
        for (String factory : new String[]{"sqlSessionFactory", "customFactory"}) {
            DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
            MapperScannerConfigurer scanner = new MapperScannerConfigurer();
            scanner.setBasePackages(new String[]{PACKAGE});
            if (!"sqlSessionFactory".equals(factory)) scanner.setSqlSessionFactoryBeanName(factory);
            scanner.postProcessBeanFactory(registry);
            assertEquals(1, registry.getBeanDefinitionsName().length);
            assertNull(registry.getSingleton(UserMapper.class.getName(), false));
            assertEquals(UserMapper.class,
                registry.getBeanDefinition(UserMapper.class.getName()).getFactoryBeanObjectType());
            assertTrue(registry.containsBeanDefinitionOfType(UserMapper.class));
            assertNull("Type checks must not instantiate MapperFactoryBean",
                registry.getSingleton(UserMapper.class.getName(), false));
            Object reference = null;
            for (PropertyValue property : registry.getBeanDefinition(UserMapper.class.getName()).getPropertyValues().getPropertyValueList()) {
                if ("sqlSessionFactory".equals(property.getName())) reference = property.getValue();
            }
            assertTrue(reference instanceof BeanReference);
            assertEquals(factory, ((BeanReference) reference).getBeanName());
        }
    }

    private void assertRejected(MapperScannerConfigurer scanner, String message) {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        BeansException error = assertThrows(BeansException.class, () -> scanner.postProcessBeanFactory(registry));
        assertEquals(message, error.getMessage());
        assertEquals("Validation must happen before registering any Mapper", 0, registry.getBeanDefinitionsName().length);
    }
}
