package org.springframework.boot.context.properties;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;
import org.springframework.boot.autoconfigure.context.properties.ConfigurationPropertiesBindException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import static org.junit.Assert.*;

public class BinderTest {

    private StandardEnvironment environment(Map<String, Object> properties) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addLast(new MapPropertySource("test", properties));
        return environment;
    }

    private AppProperties bind(Map<String, Object> properties) {
        AppProperties target = new AppProperties();
        new Binder(environment(properties)).bind("app", target);
        return target;
    }

    @Test public void createsNestedBeansAndConvertsSimpleTypes() {
        AppProperties target = bind(Map.of(
            "app.server.max-threads", "200", "app.enabled", " true ",
            "app.mode", "DEV", "app.retries", "3", "app.ratio", "1.5"));
        assertEquals(200, target.server.maxThreads);
        assertTrue(target.enabled);
        assertEquals(Mode.DEV, target.mode);
        assertEquals(3, target.retries);
        assertEquals(1.5f, target.ratio, 0.001f);
    }

    @Test public void reusesExistingNestedBeansAndKeepsUnconfiguredDefaults() {
        AppProperties target = new AppProperties();
        ServerProperties server = new ServerProperties();
        target.setServer(server);
        new Binder(environment(Map.of("app.server.host", "example.com"))).bind("app", target);
        assertSame(server, target.server);
        assertEquals(100, server.maxThreads);
        assertEquals("example.com", server.host);
        assertEquals(List.of(80), target.ports);
    }

    @Test public void missingConfigurationDoesNotCreateNestedObjectsOrInvokeGetters() {
        AppProperties target = bind(Map.of());
        assertNull(target.server);
        new Binder(environment(Map.of())).bind("app", new ThrowingGetterProperties());
    }

    @Test public void supportsCamelCaseHyphensAndUnderscores() {
        for (String name : List.of("maxThreads", "max-threads", "max_threads")) {
            assertEquals(200, bind(Map.of("app.server." + name, "200")).server.maxThreads);
        }
    }

    @Test public void higherPriorityAliasOverridesLowerPriorityCanonicalName() {
        StandardEnvironment environment = environment(Map.of("app.server.max-threads", "100"));
        environment.getPropertySources().addFirst(new MapPropertySource("commandLine",
            Map.of("app.server.maxThreads", "200")));
        AppProperties target = new AppProperties();
        new Binder(environment).bind("app", target);
        assertEquals(200, target.server.maxThreads);
    }

    @Test public void ambiguousAliasesInOneSourceAreRejected() {
        ConfigurationPropertiesBindException failure = assertThrows(ConfigurationPropertiesBindException.class,
            () -> bind(Map.of("app.server.maxThreads", "100", "app.server.max-threads", "200")));
        assertTrue(failure.getMessage().contains("Multiple equivalent property names"));
        assertTrue(failure.getMessage().contains("test"));
    }

    @Test public void bindsScalarListsInNumericIndexOrder() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("app.ports[1]", "9090");
        values.put("app.ports[0]", "8080");
        assertEquals(List.of(8080, 9090), bind(values).ports);
    }

    @Test public void bindsListsOfObjects() {
        AppProperties target = bind(Map.of(
            "app.users[0].name", "Alice", "app.users[0].enabled", "true",
            "app.users[1].name", "Bob"));
        assertEquals(2, target.users.size());
        assertEquals("Alice", target.users.get(0).name);
        assertTrue(target.users.get(0).enabled);
        assertEquals("Bob", target.users.get(1).name);
    }

    @Test public void higherPriorityListReplacesEntireLowerListIncludingNestedFields() {
        StandardEnvironment environment = environment(Map.of(
            "app.ports[0]", "80", "app.ports[1]", "81",
            "app.users[0].name", "base", "app.users[0].enabled", "true",
            "app.users[1].name", "extra"));
        environment.getPropertySources().addFirst(new MapPropertySource("profile", Map.of(
            "app.ports[0]", "9090", "app.users[0].name", "dev")));
        AppProperties target = new AppProperties();
        new Binder(environment).bind("app", target);
        assertEquals(List.of(9090), target.ports);
        assertEquals(1, target.users.size());
        assertEquals("dev", target.users.getFirst().name);
        assertFalse(target.users.getFirst().enabled);
    }

    @Test public void bindsPrimitiveArrays() {
        assertArrayEquals(new int[]{1, 2}, bind(Map.of(
            "app.weights[0]", "1", "app.weights[1]", "2")).weights);
    }

    @Test public void mergesMapKeysAcrossSourcesAndPreservesJavaDefaults() {
        StandardEnvironment environment = environment(Map.of(
            "app.limits.read", "100", "app.limits.write", "50"));
        environment.getPropertySources().addFirst(new MapPropertySource("profile",
            Map.of("app.limits.read", "200")));
        AppProperties target = new AppProperties();
        new Binder(environment).bind("app", target);
        assertEquals(Map.of("read", 200, "write", 50, "default", 10), target.limits);
    }

    @Test public void mapKeysPreserveCaseHyphensAndBracketedDots() {
        AppProperties target = bind(Map.of(
            "app.limits.Read", "1", "app.limits.read", "2",
            "app.limits[region.name]", "3", "app.limits.max-size", "4"));
        assertEquals(Integer.valueOf(1), target.limits.get("Read"));
        assertEquals(Integer.valueOf(2), target.limits.get("read"));
        assertEquals(Integer.valueOf(3), target.limits.get("region.name"));
        assertEquals(Integer.valueOf(4), target.limits.get("max-size"));
    }

    @Test public void mapObjectValuesMergeFieldsAcrossSources() {
        StandardEnvironment environment = environment(Map.of(
            "app.accounts.admin.name", "base", "app.accounts.admin.enabled", "true"));
        environment.getPropertySources().addFirst(new MapPropertySource("profile",
            Map.of("app.accounts.admin.name", "dev")));
        AppProperties target = new AppProperties();
        new Binder(environment).bind("app", target);
        assertEquals("dev", target.accounts.get("admin").name);
        assertTrue(target.accounts.get("admin").enabled);
    }

    @Test public void resolvesPlaceholdersBeforeConvertingCollectionElements() {
        assertEquals(List.of(9090), bind(Map.of(
            "selected.port", "9090", "app.ports[0]", "${selected.port}")).ports);
    }

    @Test public void usesTheEnvironmentCustomConversionService() {
        DefaultConversionService conversions = new DefaultConversionService();
        conversions.addConverter(new Converter<String, Endpoint>() {
            @Override public Endpoint convert(String value) { return new Endpoint(value); }
        });
        StandardEnvironment environment = new StandardEnvironment(conversions);
        environment.getPropertySources().addLast(new MapPropertySource("test",
            Map.of("app.endpoint", "localhost")));
        AppProperties target = new AppProperties();
        new Binder(environment).bind("app", target);
        assertEquals(new Endpoint("localhost"), target.endpoint);
    }

    @Test public void environmentVariablesBindNestedScalarProperties() {
        StandardEnvironment environment = environment(Map.of("app.server.max-threads", "100"));
        environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource("environment",
            Map.of("APP_SERVER_MAX_THREADS", "300", "APP_ENABLED", "true")));
        AppProperties target = new AppProperties();
        new Binder(environment).bind("app", target);
        assertEquals(300, target.server.maxThreads);
        assertTrue(target.enabled);
    }

    @Test public void listConversionFailureReportsElementTypeSourceAndCause() {
        StandardEnvironment environment = environment(Map.of());
        environment.getPropertySources().addFirst(new MapPropertySource("application-dev.properties",
            Map.of("app.ports[0]", "abc")));
        ConfigurationPropertiesBindException failure = assertThrows(ConfigurationPropertiesBindException.class,
            () -> new Binder(environment).bind("app", new AppProperties()));
        assertTrue(failure.getMessage().contains("app.ports[0]"));
        assertTrue(failure.getMessage().contains("java.lang.Integer"));
        assertTrue(failure.getMessage().contains("application-dev.properties"));
        assertTrue(failure.getCause() instanceof NumberFormatException);
    }

    @Test public void mapConversionFailureReportsLiteralKey() {
        ConfigurationPropertiesBindException failure = assertThrows(ConfigurationPropertiesBindException.class,
            () -> bind(Map.of("app.limits[region.name]", "abc")));
        assertTrue(failure.getMessage().contains("app.limits[region.name]"));
        assertTrue(failure.getMessage().contains("java.lang.Integer"));
    }

    @Test public void invalidBooleanAndEnumValuesFailRatherThanBeingIgnored() {
        assertThrows(ConfigurationPropertiesBindException.class, () -> bind(Map.of("app.enabled", "yes")));
        assertThrows(ConfigurationPropertiesBindException.class, () -> bind(Map.of("app.mode", "missing")));
    }

    @Test public void emptyNumericValueFailsInsteadOfPreservingDefault() {
        assertThrows(ConfigurationPropertiesBindException.class,
            () -> bind(Map.of("app.server.max-threads", "")));
    }

    @Test public void rejectsSparseAndInvalidListIndexes() {
        for (String index : List.of("1", "-1", "01", "name")) {
            assertThrows(ConfigurationPropertiesBindException.class,
                () -> bind(Map.of("app.ports[" + index + "]", "8080")));
        }
        assertThrows(ConfigurationPropertiesBindException.class, () -> bind(Map.of("app.ports", "8080,9090")));
    }

    @Test public void rejectsUnresolvedCollectionTypesAndNonStringMapKeys() {
        for (String key : List.of("app.values[0]", "app.counts[1]")) {
            assertThrows(ConfigurationPropertiesBindException.class,
                () -> new Binder(environment(Map.of(key, "1"))).bind("app", new UnsupportedProperties()));
        }
    }

    @Test public void setterFailurePreservesPropertyPathAndOriginalCause() {
        ConfigurationPropertiesBindException failure = assertThrows(ConfigurationPropertiesBindException.class,
            () -> new Binder(environment(Map.of("app.port", "-1"))).bind("app", new RejectingProperties()));
        assertTrue(failure.getMessage().contains("app.port"));
        assertEquals("port must be positive", failure.getCause().getMessage());
    }

    @Test public void missingDefaultConstructorReportsNestedObjectPath() {
        ConfigurationPropertiesBindException failure = assertThrows(ConfigurationPropertiesBindException.class,
            () -> new Binder(environment(Map.of("app.child.name", "value"))).bind("app", new NoConstructorProperties()));
        assertTrue(failure.getMessage().contains("app.child"));
        assertTrue(failure.getCause() instanceof NoSuchMethodException);
    }

    @Test public void supportsEmptyPrefixAndRetainsPathBoundaries() {
        AppProperties target = new AppProperties();
        new Binder(environment(Map.of("server.maxThreads", "200"))).bind("", target);
        assertEquals(200, target.server.maxThreads);
        assertNull(bind(Map.of("app.servermaxthreads", "200")).server);
    }

    @Test public void separateBindingsDoNotShareMutableCollections() {
        Binder binder = new Binder(environment(Map.of("app.users[0].name", "Alice")));
        AppProperties first = new AppProperties();
        AppProperties second = new AppProperties();
        binder.bind("app", first);
        binder.bind("app", second);
        assertNotSame(first.users, second.users);
        assertNotSame(first.users.getFirst(), second.users.getFirst());
    }

    @Test public void configurationPropertiesPostProcessorBindsBeforeInitialization() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.setEnvironment(environment(Map.of(
            "app.server.maxThreads", "250", "app.users[0].name", "Alice")));
        context.register(PropertiesConfiguration.class);
        try {
            context.refresh();
            AppProperties target = context.getBean(AppProperties.class);
            assertEquals(250, target.server.maxThreads);
            assertEquals("Alice", target.users.getFirst().name);
        } finally {
            context.close();
        }
    }

    @EnableConfigurationProperties(AppProperties.class)
    public static class PropertiesConfiguration {}

    enum Mode { DEV, PROD }
    record Endpoint(String host) {}

    @ConfigurationProperties(prefix = "app")
    public static class AppProperties {
        private ServerProperties server;
        private boolean enabled;
        private Mode mode;
        private short retries;
        private float ratio;
        private List<Integer> ports = List.of(80);
        private List<UserProperties> users;
        private int[] weights;
        private Map<String, Integer> limits = Map.of("default", 10);
        private Map<String, UserProperties> accounts;
        private Endpoint endpoint;

        public ServerProperties getServer() { return server; }
        public void setServer(ServerProperties value) { server = value; }
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean value) { enabled = value; }
        public Mode getMode() { return mode; }
        public void setMode(Mode value) { mode = value; }
        public short getRetries() { return retries; }
        public void setRetries(short value) { retries = value; }
        public float getRatio() { return ratio; }
        public void setRatio(float value) { ratio = value; }
        public List<Integer> getPorts() { return ports; }
        public void setPorts(List<Integer> value) { ports = value; }
        public List<UserProperties> getUsers() { return users; }
        public void setUsers(List<UserProperties> value) { users = value; }
        public int[] getWeights() { return weights; }
        public void setWeights(int[] value) { weights = value; }
        public Map<String, Integer> getLimits() { return limits; }
        public void setLimits(Map<String, Integer> value) { limits = value; }
        public Map<String, UserProperties> getAccounts() { return accounts; }
        public void setAccounts(Map<String, UserProperties> value) { accounts = value; }
        public Endpoint getEndpoint() { return endpoint; }
        public void setEndpoint(Endpoint value) { endpoint = value; }
    }

    public static class ServerProperties {
        private int maxThreads = 100;
        private String host = "localhost";
        public int getMaxThreads() { return maxThreads; }
        public void setMaxThreads(int value) { maxThreads = value; }
        public String getHost() { return host; }
        public void setHost(String value) { host = value; }
    }

    public static class UserProperties {
        private String name;
        private boolean enabled;
        public String getName() { return name; }
        public void setName(String value) { name = value; }
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean value) { enabled = value; }
    }

    public static class ThrowingGetterProperties {
        public String getValue() { throw new AssertionError("Unconfigured getter was called"); }
        public void setValue(String value) {}
    }

    @SuppressWarnings("rawtypes")
    public static class UnsupportedProperties {
        public List getValues() { return null; }
        public void setValues(List value) {}
        public Map<Integer, Integer> getCounts() { return null; }
        public void setCounts(Map<Integer, Integer> value) {}
    }

    public static class RejectingProperties {
        public void setPort(int value) { throw new IllegalArgumentException("port must be positive"); }
    }

    public static class NoConstructorProperties {
        public NoDefaultConstructor getChild() { return null; }
        public void setChild(NoDefaultConstructor value) {}
    }

    public static class NoDefaultConstructor {
        public NoDefaultConstructor(String value) {}
        public void setName(String value) {}
    }
}
