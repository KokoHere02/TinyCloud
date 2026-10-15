package org.springframework.batis.annotation;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.Arrays;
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

    @After
    public void close() throws Exception {
        try {
            if (context != null) context.close();
        } finally {
            if (keeper != null) keeper.close();
        }
    }

    @Test
    public void repeatedAnnotationsProduceOneScannerWithDistinctOrderedPackages() {
        assertScannerPackages(RepeatedConfig.class, ALPHA, BETA);
    }

    @Test
    public void eachEmptyAnnotationContributesItsOwnDefaultPackage() {
        assertScannerPackages(AlphaFixtures.MixedDefaultConfig.class, ALPHA, BETA);
    }

    @Test
    public void explicitContainerAnnotationFindsRegistrarAndMergesPackages() {
        assertScannerPackages(ContainerConfig.class, ALPHA, BETA);
    }

    @Test
    public void singleAnnotationSupportsMultiplePackagesAndRemovesDuplicates() {
        assertScannerPackages(MultiplePackagesConfig.class, ALPHA, BETA);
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

    private void assertScannerPackages(Class<?> configuration, String... expected) {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        new ConfigurationClassParser().process(configuration, registry);
        String name = configuration.getName() + ".mapperScannerConfigurer";
        assertArrayEquals(new String[]{name}, registry.getBeanDefinitionsName());
        assertEquals(MapperScannerConfigurer.class, registry.getBeanDefinition(name).getBeanClass());
        assertNull(registry.getSingleton(name, false));
        assertNull(registry.getSingleton(configuration.getName(), false));
        assertFalse(registry.containsBeanDefinition(MapperScannerRegistrar.class.getName()));
        MapperScannerConfigurer scanner = registry.getBean(name, MapperScannerConfigurer.class);
        assertArrayEquals(expected, scanner.getBasePackages());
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
        assertEquals(1, context.getBeansOfType(MapperScannerConfigurer.class).size());
        assertFalse(context.containsBean(MapperScannerRegistrar.class.getName()));
        assertFalse(context.containsBean(AlphaFixtures.UnmarkedMapper.class.getName()));
        assertFalse(context.containsBean(AlphaFixtures.MarkedClass.class.getName()));
        if (betaExpected) {
            assertEquals(2, context.getBean(BetaMapper.class).countUsers());
        } else {
            assertFalse(context.containsBean(BetaMapper.class.getName()));
        }
        MapperScannerConfigurer scanner = context.getBean(MapperScannerConfigurer.class);
        assertTrue(Arrays.asList(scanner.getBasePackages()).contains(ALPHA));
    }

    @MapperScan(basePackages = {ALPHA, BETA, ALPHA})
    public static class MultiplePackagesConfig {}

    @MapperScan(basePackages = ALPHA)
    @MapperScan(basePackages = {BETA, ALPHA})
    public static class RepeatedConfig {}

    @MapperScans({@MapperScan(basePackages = ALPHA), @MapperScan(basePackages = BETA)})
    public static class ContainerConfig {}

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

        TestContext(DataSource source, Class<?> configuration) {
            this.source = source;
            this.configuration = configuration;
        }

        @Override
        protected void loadBeanDefinitions(DefaultListableBeanFactory registry) {
            registry.addSingleton("dataSource", source);
            registry.registerBeanDefinition(configuration.getName(), new BeanDefinition(configuration));
            BeanDefinition sessionFactory = new BeanDefinition(SqlSessionFactoryBean.class);
            sessionFactory.getPropertyValues().addPropertyValue(new PropertyValue("dataSource", new BeanReference("dataSource")));
            registry.registerBeanDefinition("sqlSessionFactory", sessionFactory);
            registry.registerBeanDefinition("autowiredProcessor", new BeanDefinition(AutowiredAnnotationBeanPostProcessor.class));
            registry.registerBeanDefinition("queryService", new BeanDefinition(QueryService.class));
        }
    }
}
