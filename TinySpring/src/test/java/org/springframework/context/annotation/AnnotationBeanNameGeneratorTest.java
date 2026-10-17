package org.springframework.context.annotation;

import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.ControllerAdvice;
import org.springframework.testfixture.naming.NamingFixtures.*;

import static org.junit.Assert.*;

public class AnnotationBeanNameGeneratorTest {
    @Test
    public void honorsSupportedAnnotationNamesAndJavaBeansDefaults() {
        assertEquals("mainConfig", AnnotationBeanNameGenerator.generateBeanName(MainConfig.class));
        assertEquals("componentName", AnnotationBeanNameGenerator.generateBeanName(NamedComponent.class));
        assertEquals("controllerName", AnnotationBeanNameGenerator.generateBeanName(NamedController.class));
        assertEquals("adviceName", AnnotationBeanNameGenerator.generateBeanName(NamedAdvice.class));
        assertEquals("plainConfig", AnnotationBeanNameGenerator.generateBeanName(PlainConfig.class));
        assertEquals("URLService", AnnotationBeanNameGenerator.generateBeanName(URLService.class));
    }

    @Test
    public void explicitScanAndImportRegistrationShareOneConfigurationInstance() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(
                new Class<?>[]{MainConfig.class, ImportedConfig.class});
        try {
            assertSame(context.getBean(MainConfig.class), context.getBean("mainConfig"));
            assertEquals(1, context.getBeansOfType(MainConfig.class).size());
            assertEquals(1, context.getBeansOfType(ImportedConfig.class).size());
            assertFalse(context.containsBean(MainConfig.class.getName()));
            Result result = context.getBean(Result.class);
            assertSame(context.getBean("URLService"), result.service);
            assertSame(result, context.getBean("resultAlias"));
            assertEquals("importedConfig", context.getBeanFactory()
                    .getBeanDefinition("result").getFactoryBeanName());
            assertTrue(context.getBean("&widgetFactory") instanceof WidgetFactory);
            assertSame(context.getBean(Widget.class), context.getBean("widgetFactory"));
            // Repeating a scan is safe and keeps the same configuration singleton.
            new ClassPathBeanDefinitionScanner(context.getBeanFactory())
                    .doScan(MainConfig.class.getPackageName());
            assertSame(context.getBean(ImportedConfig.class), context.getBean("importedConfig"));
        } finally {
            context.close();
        }
    }

    @Test
    public void importAloneUsesExplicitConfigurationNameForFactoryMethod() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(
                new Class<?>[]{ImportRoot.class});
        try {
            assertTrue(context.getBean("importedConfig") instanceof ImportedConfig);
            assertSame(context.getBean("URLService"), context.getBean(Result.class).service);
        } finally {
            context.close();
        }
    }

    @Test
    public void conflictingExplicitNamesAreRejected() {
        assertThrows(BeansException.class, () -> new AnnotationConfigApplicationContext(
                new Class<?>[]{NamedComponent.class, ConflictingComponent.class}));
    }

    @Test
    public void reservedFactoryPrefixIsRejectedForAllSupportedAnnotations() {
        for (Class<?> type : new Class<?>[]{InvalidConfig.class, InvalidComponent.class,
                InvalidController.class, InvalidAdvice.class}) {
            BeansException error = assertThrows(BeansException.class,
                    () -> AnnotationBeanNameGenerator.generateBeanName(type));
            assertTrue(error.getMessage().contains("must not start with '&'"));
            assertTrue(error.getMessage().contains(type.getName()));
        }
    }

    @Test
    public void conflictingImportDoesNotReuseAnUnrelatedDefinition() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerBeanDefinition("importedConfig",
                new org.springframework.beans.factory.config.BeanDefinition(Object.class));
        assertThrows(BeansException.class, () -> new ConfigurationClassParser().process(ImportRoot.class, factory));
        assertEquals(Object.class, factory.getBeanDefinition("importedConfig").getBeanClass());
    }

    @Component("componentName") public static class NamedComponent {}
    @Component("componentName") public static class ConflictingComponent {}
    @Controller("controllerName") public static class NamedController {}
    @ControllerAdvice("adviceName") public static class NamedAdvice {}
    @Configuration public static class PlainConfig {}
    @Configuration("&config") public static class InvalidConfig {}
    @Component("&component") public static class InvalidComponent {}
    @Controller("&controller") public static class InvalidController {}
    @ControllerAdvice("&advice") public static class InvalidAdvice {}
    @Import({ImportedConfig.class, URLService.class}) public static class ImportRoot {}
}
