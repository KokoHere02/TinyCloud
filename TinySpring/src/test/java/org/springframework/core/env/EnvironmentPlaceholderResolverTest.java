package org.springframework.core.env;

import java.util.Map;

import org.junit.Test;
import org.springframework.beans.BeansException;

import static org.junit.Assert.*;

public class EnvironmentPlaceholderResolverTest {
    private EnvironmentPlaceholderResolver resolver(Map<String, Object> properties) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test", properties));
        return new EnvironmentPlaceholderResolver(environment);
    }

    @Test public void resolvesPresentProperty() {
        assertEquals("9090", resolver(Map.of("server.port", "9090")).resolveStringValue("${server.port}"));
    }

    @Test public void preservesNullAndPlainText() {
        EnvironmentPlaceholderResolver resolver = resolver(Map.of());
        assertNull(resolver.resolveStringValue(null));
        assertEquals("ordinary text", resolver.resolveStringValue("ordinary text"));
        assertEquals("", resolver.resolveStringValue(""));
    }

    @Test public void supportsDefaultValuesIncludingEmptyAndColons() {
        EnvironmentPlaceholderResolver resolver = resolver(Map.of());
        assertEquals("8080", resolver.resolveStringValue("${port:8080}"));
        assertEquals("", resolver.resolveStringValue("${label:}"));
        assertEquals("http://localhost:8080", resolver.resolveStringValue("${url:http://localhost:8080}"));
    }

    @Test public void presentEmptyValueDoesNotUseDefault() {
        assertEquals("", resolver(Map.of("label", "")).resolveStringValue("${label:default}"));
    }

    @Test public void resolvesMultipleAndEmbeddedPlaceholders() {
        assertEquals("http://localhost:9090/api", resolver(Map.of("host", "localhost", "port", "9090"))
            .resolveStringValue("http://${host}:${port}/api"));
    }

    @Test public void replacementValuesPreserveDollarSignsAndBackslashes() {
        String value = "D:\\data\\$cache\\$1";
        assertEquals(value, resolver(Map.of("path", value)).resolveStringValue("${path}"));
    }

    @Test public void missingPropertyFailsWithItsKey() {
        BeansException failure = assertThrows(BeansException.class,
            () -> resolver(Map.of()).resolveStringValue("${missing.key}"));
        assertTrue(failure.getMessage().contains("missing.key"));
    }

    @Test public void rejectsBlankKeys() {
        for (String expression : new String[]{"${}", "${:default}", "${ :default}"}) {
            assertThrows(BeansException.class, () -> resolver(Map.of()).resolveStringValue(expression));
        }
    }

    @Test public void rejectsUnclosedPlaceholders() {
        assertThrows(BeansException.class, () -> resolver(Map.of()).resolveStringValue("prefix ${port"));
    }

    @Test public void rejectsNestedPlaceholdersAsDeclaredByFirstVersion() {
        assertThrows(BeansException.class,
            () -> resolver(Map.of("inner", "8080")).resolveStringValue("${outer:${inner}}"));
    }

    @Test public void rejectsRecursivePropertyValuesInsteadOfLooping() {
        assertThrows(BeansException.class,
            () -> resolver(Map.of("one", "${two}", "two", "${one}")).resolveStringValue("${one}"));
    }

    @Test public void followsEnvironmentSourcePriority() {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addLast(new MapPropertySource("file", Map.of("port", "8080")));
        environment.getPropertySources().addFirst(new MapPropertySource("commandLine", Map.of("port", "9090")));
        assertEquals("9090", new EnvironmentPlaceholderResolver(environment).resolveStringValue("${port}"));
    }
}
