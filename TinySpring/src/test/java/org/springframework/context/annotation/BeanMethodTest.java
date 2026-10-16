package org.springframework.context.annotation;

import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import static org.junit.Assert.*;

public class BeanMethodTest {
    @Test
    public void customConfigurationNameAliasesParametersAndLifecycleWorkTogether() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerBeanDefinition("customConfig", new BeanDefinition(Config.class));
        new ConfigurationClassParser().process("customConfig", Config.class, factory);
        Product product = factory.getBean("product", Product.class);
        assertEquals("dependency", product.dependency);
        assertTrue(product.initialized);
        assertSame(product, factory.getBean("otherProduct"));
        assertSame(product, factory.getBean(Product.class));
        assertTrue(factory.containsBean("otherProduct"));
        assertEquals("customConfig", factory.getBeanDefinition("product").getFactoryBeanName());
        assertEquals(1, factory.getBean("customConfig", Config.class).calls);
    }

    @Test
    public void staticMethodDoesNotRequireConfigurationInstance() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        new ConfigurationClassParser().process("notRegistered", StaticConfig.class, factory);
        assertEquals("static", factory.getBean("staticValue"));
    }

    @Test
    public void inheritedMethodAndParameterResolutionByTypeWork() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerBeanDefinition("config", new BeanDefinition(ChildConfig.class));
        new ConfigurationClassParser().process("config", ChildConfig.class, factory);
        assertSame(factory.getBean("dependencyObject"), factory.getBean("consumer"));
    }

    @Test
    public void aliasesDoNotDuplicatePrototypeDefinitions() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerBeanDefinition("config", new BeanDefinition(Config.class));
        new ConfigurationClassParser().process("config", Config.class, factory);
        factory.getBeanDefinition("product").setScope(BeanDefinition.SCOPE_PROTOTYPE);
        assertNotSame(factory.getBean("product"), factory.getBean("otherProduct"));
        assertEquals(2, factory.getBean("config", Config.class).calls);
    }

    @Test
    public void importedConfigurationMethodsAreParsedAndInvoked() {
        AnnotationConfigApplicationContext context =
            new AnnotationConfigApplicationContext(new Class<?>[]{RootConfig.class});
        try {
            assertEquals("imported", context.getBean("importedValue"));
        } finally {
            context.close();
        }
    }

    @Test
    public void invalidReturnTypeAndNamesAreRejectedDuringParsing() {
        for (Class<?> type : new Class<?>[]{VoidConfig.class, BlankConfig.class, ReservedConfig.class}) {
            assertThrows(BeansException.class, () -> new ConfigurationClassParser()
                .process(type, new DefaultListableBeanFactory()));
        }
    }

    @Test
    public void existingDefinitionIsNotOverwritten() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        BeanDefinition existing = new BeanDefinition(Object.class);
        factory.registerBeanDefinition("product", existing);
        assertThrows(BeansException.class, () -> new ConfigurationClassParser().process(Config.class, factory));
        assertSame(existing, factory.getBeanDefinition("product"));
    }

    @Test
    public void overloadedMethodsCannotSilentlyOverwriteEachOther() {
        assertThrows(BeansException.class, () -> new ConfigurationClassParser()
            .process(OverloadedConfig.class, new DefaultListableBeanFactory()));
    }

    @Test
    public void aliasCollisionIsRejected() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerBeanDefinition("otherProduct", new BeanDefinition(Object.class));
        assertThrows(BeansException.class, () -> new ConfigurationClassParser().process(Config.class, factory));
    }

    @Test
    public void nullReturnIsReportedAsCreationFailure() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        new ConfigurationClassParser().process(NullConfig.class, factory);
        BeansException error = assertThrows(BeansException.class, () -> factory.getBean("nullValue"));
        assertTrue(error.getCause().getMessage().contains("returned null"));
    }

    public static class Config {
        int calls;
        @Bean({"product", "otherProduct"})
        private Product product(@Qualifier("dependencyAlias") String dependency) {
            calls++;
            return new Product(dependency);
        }
        @Bean({"dependency", "dependencyAlias"})
        String dependency() { return "dependency"; }
    }
    public static class Product implements InitializingBean {
        final String dependency;
        boolean initialized;
        Product(String dependency) { this.dependency = dependency; }
        public void afterPropertiesSet() { initialized = true; }
    }
    public static class StaticConfig {
        @Bean private static String staticValue() { return "static"; }
    }
    public static class ParentConfig {
        @Bean protected Dependency dependencyObject() { return new Dependency(); }
    }
    public static class Dependency {}
    public static class ChildConfig extends ParentConfig {
        @Bean Object consumer(Dependency dependency) { return dependency; }
    }
    @Import(ImportedConfig.class)
    public static class RootConfig {}
    public static class ImportedConfig {
        @Bean String importedValue() { return "imported"; }
    }
    public static class VoidConfig { @Bean public void invalid() {} }
    public static class BlankConfig { @Bean(" ") public String invalid() { return ""; } }
    public static class ReservedConfig { @Bean("&invalid") public String invalid() { return ""; } }
    public static class OverloadedConfig {
        @Bean public String value() { return ""; }
        @Bean public String value(String dependency) { return dependency; }
    }
    public static class NullConfig { @Bean public static String nullValue() { return null; } }
}
