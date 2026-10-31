package org.springframework.boot.autoconfigure.condition;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.reflect.Method;
import java.util.Map;

import org.junit.Test;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ConditionEvaluator;
import org.springframework.context.annotation.DefaultConditionContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import static org.junit.Assert.*;

public class ConditionalConditionsTest {
    private static int initializations;

    @Test
    public void defaultPropertyRuleAcceptsPresentValuesExceptFalse() {
        for (String value : new String[]{"true", "yes", ""}) {
            assertFalse(evaluator(Map.of("enabled", value)).shouldSkip(DefaultProperty.class));
        }
        assertTrue(evaluator(Map.of("enabled", "FaLsE")).shouldSkip(DefaultProperty.class));
        assertTrue(evaluator(Map.of()).shouldSkip(DefaultProperty.class));
    }

    @Test
    public void matchIfMissingAppliesOnlyWhenPropertyIsAbsent() {
        assertFalse(evaluator(Map.of()).shouldSkip(MissingAllowed.class));
        assertTrue(evaluator(Map.of("enabled", "false")).shouldSkip(MissingAllowed.class));
    }

    @Test
    public void explicitValueMatchingIsCaseInsensitive() {
        assertFalse(evaluator(Map.of("enabled", "TRUE")).shouldSkip(ExplicitProperty.class));
        assertTrue(evaluator(Map.of("enabled", "yes")).shouldSkip(ExplicitProperty.class));
    }

    @Test
    public void everyRequestedPropertyMustMatch() {
        assertFalse(evaluator(Map.of("one", "true", "two", "true")).shouldSkip(MultipleProperties.class));
        assertTrue(evaluator(Map.of("one", "true", "two", "false")).shouldSkip(MultipleProperties.class));
        assertTrue(evaluator(Map.of("one", "true")).shouldSkip(MultipleProperties.class));
    }

    @Test
    public void prefixWithOrWithoutTrailingDotFindsSameProperty() {
        ConditionEvaluator evaluator = evaluator(Map.of("tiny.cache.enabled", "true"));
        assertFalse(evaluator.shouldSkip(PlainPrefix.class));
        assertFalse(evaluator.shouldSkip(DottedPrefix.class));
    }

    @Test
    public void distinctComposedPropertyAnnotationsAreAllChecked() {
        assertFalse(evaluator(Map.of("one", "true", "two", "true")).shouldSkip(ComposedProperties.class));
        assertTrue(evaluator(Map.of("one", "true", "two", "false")).shouldSkip(ComposedProperties.class));
        assertTrue(evaluator(Map.of()).shouldSkip(ComposedProperties.class));
    }

    @Test
    public void methodConditionsUseSameDiscoveryAndMatchingRules() throws Exception {
        Method method = Methods.class.getDeclaredMethod("conditionalValue");
        assertFalse(evaluator(Map.of("enabled", "true")).shouldSkip(method));
        assertTrue(evaluator(Map.of("enabled", "false")).shouldSkip(method));
    }

    @Test
    public void classConditionRequiresAllClassesAndDoesNotInitializeThem() {
        initializations = 0;
        assertFalse(evaluator(Map.of()).shouldSkip(LazyClassPresent.class));
        assertEquals(0, initializations);
        assertTrue(evaluator(Map.of()).shouldSkip(MissingClass.class));
        assertTrue(evaluator(Map.of()).shouldSkip(ComposedMissingClass.class));
    }

    @Test
    public void classWithMissingParentIsTreatedAsUnavailable() {
        String parentName = OptionalParent.class.getName();
        String childName = OptionalChild.class.getName();
        ClassLoader loader = new ClassLoader(getClass().getClassLoader()) {
            @Override protected synchronized Class<?> loadClass(String name, boolean resolve)
                    throws ClassNotFoundException {
                if (name.equals(parentName)) throw new ClassNotFoundException(name);
                if (!name.equals(childName)) return super.loadClass(name, resolve);
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    try (java.io.InputStream input = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                        byte[] bytes = input.readAllBytes();
                        loaded = defineClass(name, bytes, 0, bytes.length);
                    } catch (java.io.IOException failure) {
                        throw new ClassNotFoundException(name, failure);
                    }
                }
                if (resolve) resolveClass(loaded);
                return loaded;
            }
        };
        DefaultConditionContext context = new DefaultConditionContext(
            new StandardEnvironment(), loader, new DefaultListableBeanFactory());
        assertFalse(new OnClassCondition().matches(context, RequiresOptionalChild.class));
    }

    @Test
    public void missingBeanInfersMethodReturnTypeAndFindsExistingSubtype() throws Exception {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        registry.registerBeanDefinition("userCache", new BeanDefinition(MemoryCache.class));
        assertFalse(new OnMissingBeanCondition().matches(context(Map.of(), registry),
            Methods.class.getDeclaredMethod("defaultCache")));
        assertNull(registry.getSingleton("userCache", false));
    }

    @Test
    public void inferredMissingBeanMatchesWhenNoDefinitionExists() throws Exception {
        assertTrue(new OnMissingBeanCondition().matches(context(Map.of(), new DefaultListableBeanFactory()),
            Methods.class.getDeclaredMethod("defaultCache")));
    }

    @Test
    public void missingBeanWithoutCriteriaRejectsClassAndVoidMethod() throws Exception {
        DefaultConditionContext context = context(Map.of(), new DefaultListableBeanFactory());
        OnMissingBeanCondition condition = new OnMissingBeanCondition();
        assertThrows(IllegalArgumentException.class, () -> condition.matches(context, NoMissingCriteria.class));
        Method method = Methods.class.getDeclaredMethod("voidDefault");
        assertThrows(IllegalArgumentException.class, () -> condition.matches(context, method));
    }

    @Test
    public void explicitNamesTypesAndAliasesPreventFallbackRegistration() {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        DefaultConditionContext context = context(Map.of(), registry);
        OnMissingBeanCondition condition = new OnMissingBeanCondition();
        assertTrue(condition.matches(context, NamedOrTyped.class));
        registry.registerBeanDefinition("actualName", new BeanDefinition(String.class));
        registry.registerAlias("actualName", "custom");
        assertFalse(condition.matches(context, NamedOrTyped.class));
        DefaultListableBeanFactory typed = new DefaultListableBeanFactory();
        typed.registerBeanDefinition("differentName", new BeanDefinition(MemoryCache.class));
        assertFalse(condition.matches(context(Map.of(), typed), NamedOrTyped.class));
    }

    @Test
    public void composedMissingBeanConditionReadsItsTypeCriteria() {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        registry.registerBeanDefinition("cache", new BeanDefinition(MemoryCache.class));
        assertTrue(new ConditionEvaluator(context(Map.of(), registry)).shouldSkip(ComposedMissingCache.class));
    }

    @Test
    public void factoryProductPreventsFallbackWithoutConstructingFactory() {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        registry.registerBeanDefinition("cacheFactory", new BeanDefinition(CacheFactory.class));
        assertTrue(new ConditionEvaluator(context(Map.of(), registry)).shouldSkip(MissingCache.class));
        assertNull(registry.getSingleton("cacheFactory", false));
    }

    private ConditionEvaluator evaluator(Map<String, Object> properties) {
        return new ConditionEvaluator(context(properties, new DefaultListableBeanFactory()));
    }

    private DefaultConditionContext context(Map<String, Object> properties, DefaultListableBeanFactory registry) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test", properties));
        return new DefaultConditionContext(environment, getClass().getClassLoader(), registry);
    }

    @ConditionalOnProperty(name = "enabled") public static class DefaultProperty {}
    @ConditionalOnProperty(name = "enabled", matchIfMissing = true) public static class MissingAllowed {}
    @ConditionalOnProperty(name = "enabled", havingValue = "true") public static class ExplicitProperty {}
    @ConditionalOnProperty(name = {"one", "two"}, havingValue = "true") public static class MultipleProperties {}
    @ConditionalOnProperty(prefix = "tiny.cache", name = "enabled", havingValue = "true") public static class PlainPrefix {}
    @ConditionalOnProperty(prefix = "tiny.cache.", name = "enabled", havingValue = "true") public static class DottedPrefix {}

    @Retention(RetentionPolicy.RUNTIME)
    @ConditionalOnProperty(name = "one", havingValue = "true") public @interface FeatureOne {}
    @Retention(RetentionPolicy.RUNTIME)
    @ConditionalOnProperty(name = "two", havingValue = "true") public @interface FeatureTwo {}
    @FeatureOne @FeatureTwo public static class ComposedProperties {}

    @ConditionalOnClass(name = "org.springframework.boot.autoconfigure.condition.ConditionalConditionsTest$LazyClass")
    public static class LazyClassPresent {}
    public static class LazyClass { static { initializations++; } }
    @ConditionalOnClass(name = {"java.lang.String", "missing.review.Dependency"}) public static class MissingClass {}
    @Retention(RetentionPolicy.RUNTIME)
    @ConditionalOnClass(name = "missing.review.Dependency") public @interface RequiresMissingClass {}
    @RequiresMissingClass public static class ComposedMissingClass {}
    public static class OptionalParent {}
    public static class OptionalChild extends OptionalParent {}
    @ConditionalOnClass(name = "org.springframework.boot.autoconfigure.condition.ConditionalConditionsTest$OptionalChild")
    public static class RequiresOptionalChild {}

    public interface Cache {}
    public static class MemoryCache implements Cache {}
    @ConditionalOnMissingBean public static class NoMissingCriteria {}
    @ConditionalOnMissingBean(value = Cache.class, name = "custom") public static class NamedOrTyped {}
    @ConditionalOnMissingBean(Cache.class) public static class MissingCache {}
    @Retention(RetentionPolicy.RUNTIME)
    @ConditionalOnMissingBean(Cache.class) public @interface WithoutCache {}
    @WithoutCache public static class ComposedMissingCache {}

    public static class Methods {
        @Bean @ConditionalOnMissingBean public Cache defaultCache() { return new MemoryCache(); }
        @ConditionalOnMissingBean public void voidDefault() {}
        @ConditionalOnProperty(name = "enabled", havingValue = "true")
        @ConditionalOnClass(name = "java.lang.String")
        public String conditionalValue() { return "value"; }
    }

    public static class CacheFactory implements FactoryBean<Cache> {
        public CacheFactory() { throw new AssertionError("Factory must not be constructed"); }
        @Override public Cache getObject() { throw new AssertionError("Product must not be constructed"); }
        @Override public Class<?> getObjectType() { throw new AssertionError("Factory must not be consulted"); }
        @Override public boolean isSingleton() { return true; }
    }
}
