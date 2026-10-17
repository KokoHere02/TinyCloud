package org.springframework.context.annotation;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import static org.junit.Assert.*;

public class ConfigurationClassParserTest {
    private final ConfigurationClassParser parser = new ConfigurationClassParser();
    private final DefaultListableBeanFactory registry = new DefaultListableBeanFactory();

    @Before
    public void reset() {
        RecordingRegistrar.importers.clear();
    }

    @Test
    public void ordinaryImportUsesDefaultBeanNameAndCanBeInstantiated() {
        parser.process(OrdinaryConfig.class, registry);
        assertEquals(ImportedBean.class, registry.getBeanDefinition("importedBean").getBeanClass());
        assertTrue(registry.getBean("importedBean") instanceof ImportedBean);
    }

    @Test
    public void registrarReceivesImportingClassAndIsNotRegisteredAsBean() {
        parser.process(RegistrarConfig.class, registry);
        assertEquals(List.of(RegistrarConfig.class), RecordingRegistrar.importers);
        assertTrue(registry.containsBeanDefinition("registeredByRegistrar"));
        assertFalse(registry.containsBeanDefinition(RecordingRegistrar.class.getName()));
    }

    @Test
    public void metaAnnotationAndDirectImportInvokeRegistrarOnlyOncePerConfiguration() {
        parser.process(MetaConfig.class, registry);
        parser.process(RegistrarConfig.class, registry);
        assertEquals(List.of(MetaConfig.class, RegistrarConfig.class), RecordingRegistrar.importers);
    }

    @Test
    public void cyclicMetaAnnotationsDoNotPreventCollectingImports() {
        parser.process(CyclicConfig.class, registry);
        assertTrue(registry.containsBeanDefinition("importedBean"));
    }

    @Test
    public void constructorFailureIncludesRegistrarNameAndOriginalCause() {
        BeansException error = assertThrows(BeansException.class, () -> parser.process(FailingConfig.class, registry));
        assertTrue(error.getMessage().contains(FailingRegistrar.class.getName()));
        assertSame(FailingRegistrar.failure, error.getCause());
        assertFalse(registry.containsBeanDefinition(FailingRegistrar.class.getName()));
    }

    @Test
    public void missingNoArgumentConstructorReportsInstantiationFailure() {
        BeansException error = assertThrows(BeansException.class, () -> parser.process(NoConstructorConfig.class, registry));
        assertTrue(error.getMessage().contains(NoDefaultConstructorRegistrar.class.getName()));
        assertTrue(error.getCause() instanceof NoSuchMethodException);
    }

    public static class ImportedBean {}

    @Import(ImportedBean.class)
    public static class OrdinaryConfig {}

    @Import(RecordingRegistrar.class)
    public static class RegistrarConfig {}

    @EnableRecording
    @Import(RecordingRegistrar.class)
    public static class MetaConfig {}

    @Retention(RetentionPolicy.RUNTIME)
    @Import(RecordingRegistrar.class)
    public @interface EnableRecording {}

    public static class RecordingRegistrar implements ImportBeanDefinitionRegistrar {
        private static final List<Class<?>> importers = new ArrayList<>();
        @Override
        public void registerBeanDefinitions(Class<?> importingClass, BeanDefinitionRegistry registry) {
            importers.add(importingClass);
            if (!registry.containsBeanDefinition("registeredByRegistrar")) {
                registry.registerBeanDefinition("registeredByRegistrar", new BeanDefinition(ImportedBean.class));
            }
        }
    }

    @CycleA
    public static class CyclicConfig {}

    @Retention(RetentionPolicy.RUNTIME)
    @CycleB
    public @interface CycleA {}

    @Retention(RetentionPolicy.RUNTIME)
    @CycleA
    @Import(ImportedBean.class)
    public @interface CycleB {}

    @Import(FailingRegistrar.class)
    public static class FailingConfig {}

    public static class FailingRegistrar implements ImportBeanDefinitionRegistrar {
        private static final IllegalStateException failure = new IllegalStateException("constructor failed");
        public FailingRegistrar() { throw failure; }
        public void registerBeanDefinitions(Class<?> importingClass, BeanDefinitionRegistry registry) {}
    }

    @Import(NoDefaultConstructorRegistrar.class)
    public static class NoConstructorConfig {}

    public static class NoDefaultConstructorRegistrar implements ImportBeanDefinitionRegistrar {
        public NoDefaultConstructorRegistrar(String argument) {}
        public void registerBeanDefinitions(Class<?> importingClass, BeanDefinitionRegistry registry) {}
    }
}
