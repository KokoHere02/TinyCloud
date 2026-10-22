package org.springframework.context.annotation;

import java.io.IOException;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.net.URL;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.testfixture.scan.alpha.AlphaFixtures;
import org.springframework.testfixture.scan.defaultpkg.DefaultFixtures;

import static org.junit.Assert.*;

public class ComponentScanConfigurationTest {
    private static final String ALPHA = "org.springframework.testfixture.scan.alpha";
    private static final String BETA = "org.springframework.testfixture.scan.beta";
    private static final String CONDITIONAL = "org.springframework.testfixture.scan.conditional";

    @Before public void resetCounts() {
        AlphaFixtures.configurationCreations = 0;
        AlphaFixtures.productCreations = 0;
    }

    @Test public void distinctComposedScansAreMerged() {
        try (TestContext context = context(MultipleRoot.class)) { assertAlphaAndBeta(context); }
    }

    @Test public void multiLevelComposedScansAreDiscovered() {
        try (TestContext context = context(NestedRoot.class)) { assertAlphaAndBeta(context); }
    }

    @Test public void directScanReplacesComposedScans() {
        try (TestContext context = context(DirectRoot.class)) {
            assertTrue(context.containsBean("betaComponent"));
            assertFalse(context.containsBean("alphaComponent"));
        }
    }

    @Test public void repeatedDirectScansReplaceAllComposedScans() {
        try (TestContext context = context(RepeatedOverrideRoot.class)) {
            assertTrue(context.containsBean("betaComponent"));
            assertFalse(context.containsBean("alphaComponent"));
            assertFalse(context.containsBean("disabledConfiguration"));
            assertFalse(context.containsBean("disabledScanValue"));
        }
    }

    @Test public void repeatedDirectScansRegisterBothPackages() {
        try (TestContext context = context(RepeatedRoot.class)) { assertAlphaAndBeta(context); }
    }

    @Test public void explicitRepeatableContainerRegistersBothPackages() {
        try (TestContext context = context(ContainerRoot.class)) { assertAlphaAndBeta(context); }
    }

    @Test public void repeatableContainerOnComposedAnnotationIsExpanded() {
        try (TestContext context = context(RepeatedMetaRoot.class)) { assertAlphaAndBeta(context); }
        Set<String> packages = AnnotationUtils.findAnnotations(RepeatedMetaRoot.class, ComponentScan.class)
            .stream().map(scan -> scan.value()[0]).collect(Collectors.toSet());
        assertEquals(Set.of(ALPHA, BETA), packages);
    }

    @Test public void emptyComposedScanDefaultsToImportingClassPackageAndSubpackages() {
        try (TestContext context = context(DefaultFixtures.DefaultRoot.class)) {
            assertTrue(context.containsBean("defaultComponent"));
            assertTrue(context.containsBean("childComponent"));
            assertFalse(context.containsBean("alphaComponent"));
        }
    }

    @Test public void emptyDirectScanOverridesComposedPackageAndUsesDefaultPackage() {
        try (TestContext context = context(DefaultFixtures.OverrideDefaultRoot.class)) {
            assertTrue(context.containsBean("defaultComponent"));
            assertFalse(context.containsBean("alphaComponent"));
        }
    }

    @Test public void blankOnlyPackagesUseDefaultPackageInsteadOfScanningClasspathRoot() {
        try (TestContext context = context(DefaultFixtures.BlankRoot.class)) {
            assertTrue(context.containsBean("defaultComponent"));
            assertFalse(context.containsBean("alphaComponent"));
        }
    }

    @Test public void duplicateNormalizedPackagesAreReadOnceIncludingRecursiveConfigurationScan() {
        withCountingLoader(loader -> {
            try (TestContext context = context(DuplicateRoot.class)) {
                assertAlphaAndBeta(context);
                assertEquals(1, loader.reads(ALPHA));
                assertEquals(1, loader.reads(BETA));
                assertEquals(1, AlphaFixtures.configurationCreations);
                assertEquals(1, AlphaFixtures.productCreations);
            }
        });
    }

    @Test public void duplicatePackagesAcrossConfigurationRootsAreReadOnce() {
        withCountingLoader(loader -> {
            try (TestContext context = context(AlphaRoot.class, OtherAlphaRoot.class)) {
                assertTrue(context.containsBean("alphaProduct"));
                assertEquals(1, loader.reads(ALPHA));
                assertEquals(1, AlphaFixtures.configurationCreations);
            }
        });
    }

    @Test public void standaloneScannerAlsoNormalizesAndDeduplicatesItsArguments() {
        withCountingLoader(loader -> {
            DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
            new ClassPathBeanDefinitionScanner(registry).doScan(ALPHA, " " + ALPHA + " ", ALPHA);
            assertTrue(registry.containsBeanDefinition("alphaComponent"));
            assertEquals(1, loader.reads(ALPHA));
        });
    }

    @Test public void multiLevelConfigurationStereotypeIsScannedAndItsMethodsAndScansAreProcessed() {
        try (TestContext context = context(ComposedConfigurationRoot.class)) {
            assertTrue(context.containsBean("featureConfig"));
            assertTrue(context.containsBean("composedNeighbor"));
            assertEquals("feature", context.getBean("featureValue"));
            assertTrue(context.containsBean("betaComponent"));
        }
    }

    @Test public void cyclicComposedAnnotationsTerminateAndStillContributeScan() {
        try (TestContext context = context(CyclicRoot.class)) {
            assertTrue(context.containsBean("alphaComponent"));
            assertEquals(1, AlphaFixtures.productCreations);
        }
    }

    @Test public void genuineBeanNameConflictsAcrossRepeatedScansRemainErrors() {
        TestContext context = new TestContext();
        context.register(ConflictRoot.class);
        try {
            BeansException failure = assertThrows(BeansException.class, context::refresh);
            assertTrue(failure.getMessage().contains("scanCollision"));
        } finally { context.close(); }
    }

    @Test public void packageCacheIsPerRefreshAndDoesNotPreventRescanningNewBeanFactory() {
        withCountingLoader(loader -> {
            try (TestContext context = context(AlphaRoot.class)) {
                context.refresh();
                assertTrue(context.containsBean("alphaComponent"));
                assertEquals(2, loader.reads(ALPHA));
                assertEquals(2, AlphaFixtures.configurationCreations);
                assertEquals(2, AlphaFixtures.productCreations);
            }
        });
    }

    private TestContext context(Class<?>... roots) {
        TestContext context = new TestContext();
        context.register(roots);
        context.refresh();
        return context;
    }
    private void assertAlphaAndBeta(TestContext context) {
        assertTrue(context.containsBean("alphaComponent"));
        assertTrue(context.containsBean("betaComponent"));
        assertEquals(1, context.getBeansOfType(AlphaFixtures.AlphaProduct.class).size());
    }
    private void withCountingLoader(java.util.function.Consumer<CountingLoader> action) {
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        CountingLoader loader = new CountingLoader(original);
        try {
            Thread.currentThread().setContextClassLoader(loader);
            action.accept(loader);
        } finally { Thread.currentThread().setContextClassLoader(original); }
    }
    private static class CountingLoader extends ClassLoader {
        private final Map<String, Integer> requests = new HashMap<>();
        CountingLoader(ClassLoader parent) { super(parent); }
        @Override public Enumeration<URL> getResources(String name) throws IOException {
            requests.merge(name, 1, Integer::sum);
            return super.getResources(name);
        }
        int reads(String basePackage) { return requests.getOrDefault(basePackage.replace('.', '/'), 0); }
    }
    private static class TestContext extends AnnotationConfigApplicationContext implements AutoCloseable {}

    @Retention(RetentionPolicy.RUNTIME) @ComponentScan(ALPHA) public @interface ScanAlpha {}
    @Retention(RetentionPolicy.RUNTIME) @ComponentScan(BETA) public @interface ScanBeta {}
    @Retention(RetentionPolicy.RUNTIME) @ScanAlpha @ScanBeta public @interface ScanBoth {}
    @Retention(RetentionPolicy.RUNTIME) @ComponentScan(ALPHA) @ComponentScan(BETA)
    public @interface RepeatedMetaScan {}
    @Retention(RetentionPolicy.RUNTIME) @CycleB public @interface CycleA {}
    @Retention(RetentionPolicy.RUNTIME) @CycleA @ComponentScan(ALPHA) public @interface CycleB {}

    @ScanAlpha @ScanBeta public static class MultipleRoot {}
    @ScanBoth public static class NestedRoot {}
    @ScanAlpha @ComponentScan(BETA) public static class DirectRoot {}
    @ScanAlpha @ComponentScan(BETA) @ComponentScan(CONDITIONAL) public static class RepeatedOverrideRoot {}
    @ComponentScan(ALPHA) @ComponentScan(BETA) public static class RepeatedRoot {}
    @ComponentScans({@ComponentScan(ALPHA), @ComponentScan(BETA)}) public static class ContainerRoot {}
    @RepeatedMetaScan public static class RepeatedMetaRoot {}
    @ComponentScan({ALPHA, " " + ALPHA + " ", ALPHA}) @ComponentScan({BETA, ALPHA})
    public static class DuplicateRoot {}
    @ComponentScan(ALPHA) public static class AlphaRoot {}
    @ScanAlpha public static class OtherAlphaRoot {}
    @ComponentScan("org.springframework.testfixture.scan.composed") public static class ComposedConfigurationRoot {}
    @CycleA public static class CyclicRoot {}
    @ComponentScan("org.springframework.testfixture.scan.conflicts.first")
    @ComponentScan("org.springframework.testfixture.scan.conflicts.second") public static class ConflictRoot {}
}
