package org.springframework.boot.autoconfigure.condition;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.DeferredImportSelector;
import org.springframework.context.annotation.*;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import static org.junit.Assert.*;

public class ConditionalLifecycleTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    private static int registrarCalls;
    private static int selectorCalls;

    @Before
    public void reset() {
        registrarCalls = 0;
        selectorCalls = 0;
    }

    @Test
    public void disabledRootDoesNotRegisterConfigurationBeansOrImports() {
        try (TestContext context = context(Map.of(), Disabled.class)) {
            assertFalse(context.containsBean("disabled"));
            assertFalse(context.containsBean("disabledValue"));
            assertFalse(context.containsBean("importedValue"));
            assertEquals(0, registrarCalls);
            assertEquals(0, selectorCalls);
        }
    }

    @Test
    public void configuredEnvironmentControlsClassAndMethodConditions() {
        try (TestContext context = context(
                Map.of("feature.enabled", "true", "method.enabled", "true"), PropertyMethods.class)) {
            assertEquals("enabled", context.getBean("propertyValue"));
            assertFalse(context.containsBean("missingClassValue"));
        }
        try (TestContext context = context(
                Map.of("feature.enabled", "true", "method.enabled", "false"), PropertyMethods.class)) {
            assertFalse(context.containsBean("propertyValue"));
        }
    }

    @Test
    public void disabledImportDoesNotLeaveAConfigurationDefinition() {
        try (TestContext context = context(Map.of(), ImportDisabled.class)) {
            assertFalse(context.containsBean("disabled"));
            assertEquals(0, registrarCalls);
            assertEquals(0, selectorCalls);
        }
    }

    @Test
    public void sameNameUserBeanWinsRegardlessOfRootOrderAndFallbackAliasIsNotRegistered() {
        for (Class<?>[] roots : new Class<?>[][]{
                {MethodDefault.class, User.class}, {User.class, MethodDefault.class}}) {
            try (TestContext context = context(Map.of(), roots)) {
                assertEquals("user", context.getBean("chosenValue", Value.class).source);
                assertFalse(context.containsBean("defaultAlias"));
            }
        }
    }

    @Test
    public void absentUserBeanRegistersFallbackAndAliases() {
        try (TestContext context = context(Map.of(), MethodDefault.class)) {
            assertEquals("default", context.getBean("chosenValue", Value.class).source);
            assertSame(context.getBean("chosenValue"), context.getBean("defaultAlias"));
        }
    }

    @Test
    public void rejectedClassConditionSuppressesItsEntireConfiguration() {
        try (TestContext context = context(Map.of(), ClassDefault.class, User.class)) {
            assertFalse(context.containsBean("classDefault"));
            assertFalse(context.containsBean("classDefaultValue"));
            assertFalse(context.containsBean("importedValue"));
            assertEquals(0, registrarCalls);
            assertEquals(0, selectorCalls);
        }
    }

    @Test
    public void acceptedClassConditionProcessesItsImportsAndNestedSelectors() {
        try (TestContext context = context(Map.of(), ClassDefault.class)) {
            assertEquals("class default", context.getBean("classDefaultValue", Value.class).source);
            assertEquals("imported", context.getBean("importedValue"));
            assertEquals(1, registrarCalls);
            // The same selector is imported by two distinct configurations.
            assertEquals(2, selectorCalls);
        }
    }

    @Test
    public void disabledExistingDefinitionCannotSuppressFallback() {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        registry.registerBeanDefinition("methodDefault", new BeanDefinition(MethodDefault.class));
        registry.registerBeanDefinition("disabledValue", new BeanDefinition(DisabledValue.class));
        ConfigurationClassParser parser = new ConfigurationClassParser();
        parser.processConfigurations(registry.getBeanDefinitionsName(), registry);
        parser.finishConfigurationProcessing(registry, getClass().getClassLoader());
        assertFalse(registry.containsBeanDefinition("disabledValue"));
        assertTrue(registry.containsBeanDefinition("chosenValue"));
    }

    @Test
    public void multipleFallbacksRegisterOneProductInStableDiscoveryOrder() {
        try (TestContext context = context(Map.of(), MethodDefault.class, OtherDefault.class)) {
            assertEquals(1, context.getBeansOfType(Value.class).size());
            assertEquals("default", context.getBean(Value.class).source);
        }
    }

    @Test
    public void classConditionDoesNotSeeItsOwnProvisionalDefinition() {
        try (TestContext context = context(Map.of(), SelfConditional.class)) {
            assertTrue(context.containsBean("selfConditional"));
            assertEquals("self", context.getBean("selfValue"));
        }
    }

    @Test
    public void deferredImportsContributeOrdinaryBeansBeforeMissingBeanMethods() {
        try (TestContext context = context(Map.of(), MethodDefault.class, EnableUserSelector.class)) {
            assertEquals("user", context.getBean("chosenValue", Value.class).source);
            assertFalse(context.containsBean("defaultAlias"));
        }
    }

    @Test
    public void deferredSelectorsAreConsumedOnceIncludingNestedCycles() {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        ConfigurationClassParser parser = new ConfigurationClassParser();
        parser.process(EnableCounting.class, registry);
        parser.finishConfigurationProcessing(registry, null);
        parser.finishConfigurationProcessing(registry, null);
        parser.processDeferredImports(registry, null);
        assertEquals(1, selectorCalls);
        assertTrue(registry.containsBeanDefinition("importedValue"));
    }

    @Test
    public void missingBeanCheckUsesFactoryProductMetadataWithoutCreatingFactory() {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        registry.registerBeanDefinition("valueFactory", new BeanDefinition(ValueFactory.class));
        ConfigurationClassParser parser = new ConfigurationClassParser();
        parser.process(MethodDefault.class, registry);
        parser.finishConfigurationProcessing(registry, getClass().getClassLoader());
        assertFalse(registry.containsBeanDefinition("chosenValue"));
        assertNull(registry.getSingleton("valueFactory", false));
    }

    @Test
    public void scannerFiltersDisabledClassesAndDefersClassMissingBeanConditions() {
        try (TestContext context = context(Map.of(), Scan.class)) {
            assertFalse(context.containsBean("disabledScanned"));
            assertFalse(context.containsBean("disabledScannedClass"));
            assertFalse(context.containsBean("scannedFallback"));
            assertEquals("scanned user", context.getBean(Value.class).source);
        }
    }

    @Test
    public void rejectedClassDoesNotRunComponentScan() {
        try (TestContext context = context(Map.of(), DisabledScanning.class, User.class)) {
            assertFalse(context.containsBean("disabledScanning"));
            assertFalse(context.containsBean("scannedUser"));
            assertEquals("user", context.getBean(Value.class).source);
        }
    }

    @Test
    public void importsResourceDiscoveryRespectsConditionsAndUserOverrides() throws Exception {
        Path root = temporary.newFolder("contribution").toPath();
        Path imports = root.resolve("META-INF/tinyboot/AutoConfiguration.imports");
        Files.createDirectories(imports.getParent());
        Files.writeString(imports, "# test contribution\n" + DiscoveredDefault.class.getName() + "\n"
            + Disabled.class.getName() + "\n" + DiscoveredDefault.class.getName() + "\n", StandardCharsets.UTF_8);
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        try (URLClassLoader loader = new URLClassLoader(new java.net.URL[]{root.toUri().toURL()}, original)) {
            Thread.currentThread().setContextClassLoader(loader);
            try (TestContext context = context(Map.of(), EnableDiscovery.class)) {
                assertFalse(context.containsBean("discoveredDefault"));
                assertFalse(context.containsBean("chosenValue"));
                assertFalse(context.containsBean("disabled"));
            }
            try (TestContext context = context(Map.of("feature.enabled", "true"), EnableDiscovery.class)) {
                assertEquals("discovered", context.getBean(Value.class).source);
            }
            try (TestContext context = context(Map.of("feature.enabled", "true"), EnableDiscovery.class, User.class)) {
                assertEquals("user", context.getBean(Value.class).source);
                assertFalse(context.containsBean("discoveredAlias"));
            }
        } finally {
            Thread.currentThread().setContextClassLoader(original);
        }
    }

    @Test
    public void absentOptionalClassSkipsConfigurationBeforeReflectingItsBeanMethods() throws Exception {
        String optional = OptionalDependency.class.getName();
        String config = OptionalConfiguration.class.getName();
        ClassLoader loader = new ClassLoader(getClass().getClassLoader()) {
            @Override protected synchronized Class<?> loadClass(String name, boolean resolve)
                    throws ClassNotFoundException {
                if (name.equals(optional)) throw new ClassNotFoundException(name);
                if (!name.equals(config)) return super.loadClass(name, resolve);
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    try (InputStream input = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                        byte[] bytes = input.readAllBytes();
                        loaded = defineClass(name, bytes, 0, bytes.length);
                    } catch (IOException failure) {
                        throw new ClassNotFoundException(name, failure);
                    }
                }
                if (resolve) resolveClass(loaded);
                return loaded;
            }
        };
        Class<?> type = Class.forName(config, false, loader);
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        try {
            Thread.currentThread().setContextClassLoader(loader);
            try (TestContext context = context(Map.of(), type)) {
                assertFalse(context.containsBean("optionalConfiguration"));
            }
        } finally {
            Thread.currentThread().setContextClassLoader(original);
        }
    }

    private TestContext context(Map<String, Object> properties, Class<?>... roots) {
        TestContext context = new TestContext();
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test", properties));
        context.setEnvironment(environment);
        context.register(roots);
        context.refresh();
        return context;
    }

    private static class TestContext extends AnnotationConfigApplicationContext implements AutoCloseable {}

    public static class Value {
        public final String source;
        public Value(String source) { this.source = source; }
    }
    @ConditionalOnProperty(name = "never.enabled")
    @Import({RecordingRegistrar.class, CountingSelector.class, Imported.class})
    public static class Disabled {
        public Disabled() { throw new AssertionError("Disabled configuration was instantiated"); }
        @Bean public String disabledValue() { throw new AssertionError(); }
    }
    @ConditionalOnProperty(name = "feature.enabled")
    public static class PropertyMethods {
        @Bean @ConditionalOnProperty(name = "method.enabled")
        public String propertyValue() { return "enabled"; }
        @Bean @ConditionalOnClass(name = "missing.optional.Dependency")
        public String missingClassValue() { throw new AssertionError(); }
    }
    @Import(Disabled.class) public static class ImportDisabled {}
    public static class MethodDefault {
        @Bean({"chosenValue", "defaultAlias"}) @ConditionalOnMissingBean
        public Value defaultValue() { return new Value("default"); }
    }
    public static class OtherDefault {
        @Bean @ConditionalOnMissingBean
        public Value anotherValue() { return new Value("other"); }
    }
    public static class User {
        @Bean public Value chosenValue() { return new Value("user"); }
    }
    @ConditionalOnMissingBean(Value.class)
    @Import({RecordingRegistrar.class, CountingSelector.class})
    public static class ClassDefault {
        @Bean public Value classDefaultValue() { return new Value("class default"); }
    }
    @ConditionalOnProperty(name = "never.enabled")
    public static class DisabledValue extends Value {
        public DisabledValue() { super("disabled"); }
    }
    @ConditionalOnMissingBean(SelfConditional.class)
    public static class SelfConditional {
        @Bean public String selfValue() { return "self"; }
    }
    @Import(UserSelector.class) public static class EnableUserSelector {}
    public static class UserSelector implements DeferredImportSelector {
        @Override public String[] selectImports(Class<?> importingClass, ClassLoader loader) {
            return new String[]{User.class.getName()};
        }
    }
    @Import(CountingSelector.class) public static class EnableCounting {}
    public static class CountingSelector implements DeferredImportSelector {
        @Override public String[] selectImports(Class<?> importingClass, ClassLoader loader) {
            selectorCalls++;
            return new String[]{Imported.class.getName(), Imported.class.getName()};
        }
    }
    @Import(EnableCounting.class)
    public static class Imported {
        @Bean public String importedValue() { return "imported"; }
    }
    public static class RecordingRegistrar implements ImportBeanDefinitionRegistrar {
        @Override public void registerBeanDefinitions(Class<?> importingClass, BeanDefinitionRegistry registry) {
            registrarCalls++;
        }
    }
    public static class ValueFactory implements FactoryBean<Value> {
        public ValueFactory() { throw new AssertionError("Factory created during condition matching"); }
        @Override public Value getObject() { throw new AssertionError(); }
        @Override public Class<?> getObjectType() { throw new AssertionError(); }
        @Override public boolean isSingleton() { return true; }
    }
    @ComponentScan("org.springframework.boot.testfixture.conditions") public static class Scan {}
    @ConditionalOnMissingBean(Value.class)
    @ComponentScan("org.springframework.boot.testfixture.conditions")
    public static class DisabledScanning {}
    @EnableAutoConfiguration public static class EnableDiscovery {}
    @AutoConfiguration @ConditionalOnProperty(name = "feature.enabled")
    public static class DiscoveredDefault {
        @Bean({"chosenValue", "discoveredAlias"}) @ConditionalOnMissingBean
        public Value discoveredValue() { return new Value("discovered"); }
    }
    public static class OptionalDependency {}
    @ConditionalOnClass(name = "org.springframework.boot.autoconfigure.condition.ConditionalLifecycleTest$OptionalDependency")
    public static class OptionalConfiguration {
        @Bean public OptionalDependency optionalValue() { throw new AssertionError(); }
    }
}
