package org.springframework.batis.annotation;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.UUID;
import javax.sql.DataSource;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Test;
import org.springframework.batis.mapper.MapperFactoryBean;
import org.springframework.batis.mapper.MapperScannerConfigurer;
import org.springframework.batis.scanfixture.alpha.AlphaFixtures;
import org.springframework.batis.scanfixture.alpha.AlphaFixtures.AlphaMapper;
import org.springframework.batis.scanfixture.beta.BetaMapper;
import org.springframework.batis.spring.SqlSessionFactoryBean;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.AutowiredAnnotationBeanPostProcessor;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanReference;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.ConfigurationClassParser;
import org.springframework.context.support.AbstractRefreshableApplicationContext;

import static org.junit.Assert.*;

public class MapperScanIntegrationTest {
    private static final String ALPHA = "org.springframework.batis.scanfixture.alpha";
    private static final String BETA = "org.springframework.batis.scanfixture.beta";
    private TestContext context;
    private Connection keeper;
    private Connection secondKeeper;

    @After
    public void close() throws Exception {
        try {
            if (context != null) context.close();
        } finally {
            try {
                if (keeper != null) keeper.close();
            } finally {
                if (secondKeeper != null) secondKeeper.close();
            }
        }
    }

    @Test
    public void repeatedAnnotationsProduceSeparateScannersWithTheirOwnPackages() {
        assertScanners(RepeatedConfig.class, new String[][]{{ALPHA}, {BETA, ALPHA}},
            "sqlSessionFactory", "sqlSessionFactory");
    }

    @Test
    public void eachEmptyAnnotationContributesItsOwnDefaultPackage() {
        assertScanners(AlphaFixtures.MixedDefaultConfig.class, new String[][]{{ALPHA}, {BETA}},
            "sqlSessionFactory", "sqlSessionFactory");
    }

    @Test
    public void explicitContainerAnnotationCreatesSeparateScanners() {
        assertScanners(ContainerConfig.class, new String[][]{{ALPHA}, {BETA}},
            "sqlSessionFactory", "sqlSessionFactory");
    }

    @Test
    public void singleAnnotationKeepsAllPackagesInOneScanner() {
        assertScanners(MultiplePackagesConfig.class, new String[][]{{ALPHA, BETA, ALPHA}}, "sqlSessionFactory");
    }

    @Test
    public void missingAndEmptyContainerAnnotationsDoNotRegisterScanner() {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        new MapperScannerRegistrar().registerBeanDefinitions(UnannotatedConfig.class, registry);
        new ConfigurationClassParser().process(EmptyContainerConfig.class, registry);
        assertEquals(0, registry.getBeanDefinitionsName().length);
    }

    @Test
    public void defaultPackageScansMapperAndInjectsQueryableProxyIntoService() throws Exception {
        assertContext(AlphaFixtures.DefaultConfig.class, false);
    }

    @Test
    public void multiplePackagesAreScannedDuringContextRefresh() throws Exception {
        assertContext(MultiplePackagesConfig.class, true);
    }

    @Test
    public void repeatedAnnotationsAreDiscoveredDuringContextRefresh() throws Exception {
        assertContext(RepeatedConfig.class, true);
    }

    @Test
    public void explicitContainerAnnotationIsDiscoveredDuringContextRefresh() throws Exception {
        assertContext(ContainerConfig.class, true);
    }

    @Test
    public void defaultAndExplicitPackagesWorkTogetherDuringContextRefresh() throws Exception {
        assertContext(AlphaFixtures.MixedDefaultConfig.class, true);
    }

    @Test
    public void separateAnnotationsPreservePackageAndFactoryAssociations() {
        assertScanners(TwoFactoriesConfig.class, new String[][]{{ALPHA}, {BETA}}, "alphaFactory", "betaFactory");
    }

    @Test
    public void separateFactoriesQueryTheirOwnDatabasesWithoutDefaultFactory() throws Exception {
        JdbcDataSource alphaSource = new JdbcDataSource();
        alphaSource.setURL("jdbc:h2:mem:alpha_" + UUID.randomUUID());
        JdbcDataSource betaSource = new JdbcDataSource();
        betaSource.setURL("jdbc:h2:mem:beta_" + UUID.randomUUID());
        keeper = alphaSource.getConnection();
        secondKeeper = betaSource.getConnection();
        try (var statement = keeper.createStatement()) {
            statement.execute("CREATE TABLE users (id INT PRIMARY KEY, name VARCHAR(30))");
            statement.execute("INSERT INTO users VALUES (1, 'Alpha database')");
        }
        try (var statement = secondKeeper.createStatement()) {
            statement.execute("CREATE TABLE users (id INT PRIMARY KEY, name VARCHAR(30))");
            statement.execute("INSERT INTO users VALUES (1, 'Beta'), (2, 'Beta'), (3, 'Beta')");
        }
        context = new TestContext(alphaSource, TwoFactoriesConfig.class, betaSource);
        context.refresh();
        assertFalse(context.containsBean("sqlSessionFactory"));
        assertEquals("Alpha database", context.getBean(QueryService.class).findName());
        assertEquals(3, context.getBean(BetaMapper.class).countUsers());
        org.batis.session.SqlSessionFactory alpha = context.getBean("alphaFactory", org.batis.session.SqlSessionFactory.class);
        org.batis.session.SqlSessionFactory beta = context.getBean("betaFactory", org.batis.session.SqlSessionFactory.class);
        assertSame(alphaSource, alpha.getConfiguration().getDataSource());
        assertSame(betaSource, beta.getConfiguration().getDataSource());
        assertTrue(alpha.getConfiguration().hasMapper(AlphaMapper.class));
        assertFalse(alpha.getConfiguration().hasMapper(BetaMapper.class));
        assertTrue(beta.getConfiguration().hasMapper(BetaMapper.class));
        assertFalse(beta.getConfiguration().hasMapper(AlphaMapper.class));
    }

    private void assertScanners(Class<?> configuration, String[][] packages, String... factories) {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        new ConfigurationClassParser().process(configuration, registry);
        assertEquals(packages.length, registry.getBeanDefinitionsName().length);
        for (int index = 0; index < packages.length; index++) {
            String name = configuration.getName() + ".mapperScannerConfigurer#" + index;
            assertEquals(MapperScannerConfigurer.class, registry.getBeanDefinition(name).getBeanClass());
            assertNull(registry.getSingleton(name, false));
            MapperScannerConfigurer scanner = registry.getBean(name, MapperScannerConfigurer.class);
            assertArrayEquals(packages[index], scanner.getBasePackages());
            assertEquals(factories[index], scanner.getSqlSessionFactoryBeanName());
        }
        assertNull(registry.getSingleton(configuration.getName(), false));
        assertFalse(registry.containsBeanDefinition(MapperScannerRegistrar.class.getName()));
    }

    private void assertContext(Class<?> configuration, boolean betaExpected) throws Exception {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:mapper_scan_" + UUID.randomUUID());
        keeper = source.getConnection();
        try (var statement = keeper.createStatement()) {
            statement.execute("CREATE TABLE users (id INT PRIMARY KEY, name VARCHAR(30))");
            statement.execute("INSERT INTO users VALUES (1, 'Alice'), (2, 'Bob')");
        }
        context = new TestContext(source, configuration);
        context.refresh();
        AlphaMapper mapper = context.getBean(AlphaMapper.class);
        QueryService service = context.getBean(QueryService.class);
        assertTrue(Proxy.isProxyClass(mapper.getClass()));
        assertSame(mapper, service.mapper);
        assertSame(mapper, context.getBean(AlphaMapper.class.getName()));
        assertEquals("Alice", service.findName());
        MapperFactoryBean<?> factory = context.getBean("&" + AlphaMapper.class.getName(), MapperFactoryBean.class);
        assertEquals(AlphaMapper.class, factory.getObjectType());
        assertEquals(configuration.getAnnotationsByType(MapperScan.class).length,
            context.getBeansOfType(MapperScannerConfigurer.class).size());
        assertFalse(context.containsBean(MapperScannerRegistrar.class.getName()));
        assertFalse(context.containsBean(AlphaFixtures.UnmarkedMapper.class.getName()));
        assertFalse(context.containsBean(AlphaFixtures.MarkedClass.class.getName()));
        if (betaExpected) {
            assertEquals(2, context.getBean(BetaMapper.class).countUsers());
        } else {
            assertFalse(context.containsBean(BetaMapper.class.getName()));
        }
        assertEquals(ALPHA, context.getBean(configuration.getName() + ".mapperScannerConfigurer#0",
            MapperScannerConfigurer.class).getBasePackages()[0]);
    }

    @MapperScan(basePackages = {ALPHA, BETA, ALPHA})
    public static class MultiplePackagesConfig {}

    @MapperScan(basePackages = ALPHA)
    @MapperScan(basePackages = {BETA, ALPHA})
    public static class RepeatedConfig {}

    @MapperScans({@MapperScan(basePackages = ALPHA), @MapperScan(basePackages = BETA)})
    public static class ContainerConfig {}

    @MapperScan(basePackages = ALPHA, sqlSessionFactoryRef = "alphaFactory")
    @MapperScan(basePackages = BETA, sqlSessionFactoryRef = "betaFactory")
    public static class TwoFactoriesConfig {}

    @MapperScans({})
    public static class EmptyContainerConfig {}

    public static class UnannotatedConfig {}

    public static class QueryService {
        @Autowired
        private AlphaMapper mapper;
        public String findName() { return mapper.findName(); }
    }

    private static class TestContext extends AbstractRefreshableApplicationContext {
        private final DataSource source;
        private final Class<?> configuration;
        private final DataSource secondSource;

        TestContext(DataSource source, Class<?> configuration) {
            this(source, configuration, null);
        }

        TestContext(DataSource source, Class<?> configuration, DataSource secondSource) {
            this.source = source;
            this.configuration = configuration;
            this.secondSource = secondSource;
        }

        @Override
        protected void loadBeanDefinitions(DefaultListableBeanFactory registry) {
            registry.registerBeanDefinition(configuration.getName(), new BeanDefinition(configuration));
            if (secondSource == null) {
                registerFactory(registry, "dataSource", source, "sqlSessionFactory");
            } else {
                registerFactory(registry, "alphaSource", source, "alphaFactory");
                registerFactory(registry, "betaSource", secondSource, "betaFactory");
            }
            registry.registerBeanDefinition("autowiredProcessor", new BeanDefinition(AutowiredAnnotationBeanPostProcessor.class));
            registry.registerBeanDefinition("queryService", new BeanDefinition(QueryService.class));
        }

        private void registerFactory(DefaultListableBeanFactory registry, String sourceName, DataSource source, String factoryName) {
            registry.addSingleton(sourceName, source);
            BeanDefinition sessionFactory = new BeanDefinition(SqlSessionFactoryBean.class);
            sessionFactory.getPropertyValues().addPropertyValue(new PropertyValue("dataSource", new BeanReference(sourceName)));
            registry.registerBeanDefinition(factoryName, sessionFactory);
        }
    }
}
