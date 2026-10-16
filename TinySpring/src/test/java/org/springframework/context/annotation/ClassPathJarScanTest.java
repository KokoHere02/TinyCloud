package org.springframework.context.annotation;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Collectors;
import javax.tools.ToolProvider;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.stereotype.Component;

import static org.junit.Assert.*;

public class ClassPathJarScanTest {
    @Rule
    public TemporaryFolder temporary = new TemporaryFolder();
    private Path classes;

    @Before
    public void compileFixtures() throws Exception {
        Path sources = temporary.newFolder("fixture sources").toPath();
        classes = temporary.newFolder("fixture classes").toPath();
        write(sources, "scantest.pkg.First", """
            package scantest.pkg;
            @org.springframework.stereotype.Component
            public class First {
                static {
                    if (Boolean.parseBoolean("true")) throw new IllegalStateException("Must not initialize during scanning");
                }
            }
            """);
        write(sources, "scantest.pkg.Second", """
            package scantest.pkg;
            @org.springframework.stereotype.Component public class Second {}
            """);
        write(sources, "scantest.pkg.child.Third", """
            package scantest.pkg.child;
            @org.springframework.stereotype.Component public class Third {}
            """);
        write(sources, "scantest.pkgextra.Outside", """
            package scantest.pkgextra;
            @org.springframework.stereotype.Component public class Outside {}
            """);
        write(sources, "scantest.pkg.Filters", """
            package scantest.pkg;
            public class Filters {
                @org.springframework.stereotype.Component public abstract static class AbstractComponent {}
                @org.springframework.stereotype.Component public interface MarkedInterface {}
                @org.springframework.stereotype.Component
                @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
                public @interface Marker {}
                @Marker public static class MetaComponent {}
                public static class Unmarked {}
            }
            """);
        List<String> arguments = new java.util.ArrayList<>(List.of("-classpath",
            Path.of(Component.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString(),
            "-d", classes.toString()));
        try (var paths = Files.walk(sources)) {
            arguments.addAll(paths.filter(path -> path.toString().endsWith(".java")).map(Path::toString).toList());
        }
        assertNotNull("Tests require a JDK compiler", ToolProvider.getSystemJavaCompiler());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, arguments.toArray(String[]::new)));
    }

    @Test
    public void jarScanFindsSubpackagesAndMetaAnnotationsWithoutInitializingClasses() throws Exception {
        Path jar = jar("components with spaces.jar", name -> true);
        try (URLClassLoader loader = loader(jar)) {
            Set<Class<?>> candidates = scan(loader, new ClassPathScanningCandidateComponentProvider());
            assertEquals(Set.of("scantest.pkg.First", "scantest.pkg.Second", "scantest.pkg.child.Third",
                "scantest.pkg.Filters$MetaComponent"), names(candidates));
            for (Class<?> candidate : candidates) assertSame(loader, candidate.getClassLoader());
        }
    }

    @Test
    public void jarScanUsesSubclassCandidateRulesForInterfaceScanners() throws Exception {
        Path jar = jar("interfaces.jar", name -> true);
        ClassPathScanningCandidateComponentProvider provider = new ClassPathScanningCandidateComponentProvider() {
            @Override
            protected boolean isCandidateComponent(Class<?> type) {
                return type.isInterface() && !type.isAnnotation();
            }
        };
        try (URLClassLoader loader = loader(jar)) {
            assertEquals(Set.of("scantest.pkg.Filters$MarkedInterface"), names(scan(loader, provider)));
        }
    }

    @Test
    public void scanCombinesMultipleJarsAndExplodedClasses() throws Exception {
        Path first = jar("first.jar", name -> name.equals("scantest/pkg/First.class"));
        Path second = jar("second.jar", name -> name.equals("scantest/pkg/Second.class"));
        Path exploded = temporary.newFolder("exploded with spaces").toPath();
        Path third = exploded.resolve("scantest/pkg/child/Third.class");
        Files.createDirectories(third.getParent());
        Files.copy(classes.resolve("scantest/pkg/child/Third.class"), third);
        try (URLClassLoader loader = loader(first, second, exploded)) {
            assertEquals(Set.of("scantest.pkg.First", "scantest.pkg.Second", "scantest.pkg.child.Third"),
                names(scan(loader, new ClassPathScanningCandidateComponentProvider())));
        }
    }

    @Test
    public void repeatedScanAndClassLoadingStillWorkAfterClosingOwnedJarFile() throws Exception {
        Path jar = jar("repeated.jar", name -> name.equals("scantest/pkg/Second.class"));
        try (URLClassLoader loader = loader(jar)) {
            ClassPathScanningCandidateComponentProvider provider = new ClassPathScanningCandidateComponentProvider();
            assertEquals(Set.of("scantest.pkg.Second"), names(scan(loader, provider)));
            assertEquals(Set.of("scantest.pkg.Second"), names(scan(loader, provider)));
            assertEquals("scantest.pkg.Second", loader.loadClass("scantest.pkg.Second").getDeclaredConstructor().newInstance().getClass().getName());
        }
        Files.delete(jar); // The scanner must not retain a file handle after the loader closes.
        assertFalse(Files.exists(jar));
    }

    @Test
    public void directoryScanWithSpacesKeepsExistingFilteringBehavior() throws Exception {
        try (URLClassLoader loader = loader(classes)) {
            assertEquals(Set.of("scantest.pkg.First", "scantest.pkg.Second", "scantest.pkg.child.Third",
                "scantest.pkg.Filters$MetaComponent"), names(scan(loader, new ClassPathScanningCandidateComponentProvider())));
        }
    }

    private Set<Class<?>> scan(ClassLoader loader, ClassPathScanningCandidateComponentProvider provider) {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        try {
            thread.setContextClassLoader(loader);
            return provider.scan("scantest.pkg", Component.class);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    private Set<String> names(Set<Class<?>> classes) {
        return classes.stream().map(Class::getName).collect(Collectors.toSet());
    }

    private URLClassLoader loader(Path... paths) throws Exception {
        URL[] urls = new URL[paths.length];
        for (int i = 0; i < paths.length; i++) urls[i] = paths[i].toUri().toURL();
        return new URLClassLoader(urls, getClass().getClassLoader());
    }

    private void write(Path root, String className, String source) throws Exception {
        Path path = root.resolve(className.replace('.', '/') + ".java");
        Files.createDirectories(path.getParent());
        Files.writeString(path, source);
    }

    private Path jar(String fileName, Predicate<String> include) throws Exception {
        Path path = temporary.getRoot().toPath().resolve(fileName);
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(path))) {
            // Standard package directory entries make ClassLoader.getResources(packagePath) discoverable.
            output.putNextEntry(new JarEntry("scantest/pkg/"));
            output.closeEntry();
            try (var files = Files.walk(classes)) {
                for (Path file : files.filter(Files::isRegularFile).toList()) {
                    String name = classes.relativize(file).toString().replace('\\', '/');
                    if (!include.test(name)) continue;
                    output.putNextEntry(new JarEntry(name));
                    Files.copy(file, output);
                    output.closeEntry();
                }
            }
        }
        return path;
    }
}
