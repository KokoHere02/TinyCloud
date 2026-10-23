package org.springframework.boot.autoconfigure.batis;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.UUID;
import javax.sql.DataSource;

import org.batis.session.SqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.batis.annotation.MapperScan;
import org.springframework.batis.spring.SqlSessionFactoryBean;
import org.springframework.batis.spring.SqlSessionTemplate;
import org.springframework.beans.BeansException;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.batis.fixture.UserMapper;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.Assert.*;

/** Exercise discovery through the module's real AutoConfiguration.imports resource. */
public class TinyBatisAutoConfigurationIntegrationTest {
    private static final String MAPPERS = "org.springframework.boot.autoconfigure.batis.fixture";
    private ConfigurableApplicationContext context;
    private Connection observer;
    private String url;

    @Before
    public void createDatabase() throws Exception {
        url = "jdbc:h2:mem:autoconfiguration_" + UUID.randomUUID();
        // Keep the database alive and observe committed data on an independent connection.
        observer = DriverManager.getConnection(url, "sa", "");
        try (var statement = observer.createStatement()) {
            statement.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, name VARCHAR(50))");
            statement.executeUpdate("INSERT INTO users VALUES (1, 'Alice')");
        }
    }

    @After
    public void closeContextAndDatabase() throws Exception {
        try {
            if (context != null) context.close();
        } finally {
            if (observer != null) observer.close();
        }
    }

    @Test
    public void defaultsAreDiscoveredAndScannedMapperExecutesRealQuery() {
        start(MapperApplication.class, true);
        SqlSessionFactory factory = context.getBean(SqlSessionFactory.class);
        SqlSessionTemplate template = context.getBean(SqlSessionTemplate.class);
        DataSourceTransactionManager manager = context.getBean(DataSourceTransactionManager.class);

        assertEquals(1, context.getBeansOfType(SqlSessionFactory.class).size());
        assertEquals(1, context.getBeansOfType(SqlSessionTemplate.class).size());
        assertEquals(1, context.getBeansOfType(PlatformTransactionManager.class).size());
        assertSame(context.getBean(DataSource.class), factory.getConfiguration().getDataSource());
        assertSame(factory, template.getSqlSessionFactory());
        assertSame(context.getBean(DataSource.class), manager.getDataSource());
        assertEquals("Alice", context.getBean(UserMapper.class).findName(1));
    }

    @Test
    public void transactionalServiceCommitsSuccessAndRollsBackFailure() throws Exception {
        start(ServiceApplication.class, true);
        UserOperations service = context.getBean(UserOperations.class);

        service.add(2, "Bob");
        assertEquals(1, countRows(2));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> service.addThenFail(3, "Must roll back"));
        assertEquals("rollback", failure.getMessage());
        assertEquals(0, countRows(3));
        assertEquals(1, countRows(2));
    }

    @Test
    public void userInfrastructureReplacesDefaultsAndMapperUsesCustomTemplate() throws Exception {
        start(CustomInfrastructure.class, true);
        CustomInfrastructure configuration = context.getBean(CustomInfrastructure.class);

        assertEquals(1, context.getBeansOfType(SqlSessionFactory.class).size());
        assertEquals(1, context.getBeansOfType(SqlSessionTemplate.class).size());
        assertEquals(1, context.getBeansOfType(PlatformTransactionManager.class).size());
        assertSame(configuration.factory, context.getBean("&sqlSessionFactory"));
        assertSame(configuration.factory.getObject(), context.getBean(SqlSessionFactory.class));
        assertSame(configuration.template, context.getBean(SqlSessionTemplate.class));
        assertSame(configuration.manager, context.getBean(PlatformTransactionManager.class));
        assertEquals("Alice", context.getBean(UserMapper.class).findName(1));
        assertTrue("Mapper must be created through the user-provided Template",
            configuration.template.mapperCreations > 0);
    }

    @Test
    public void disabledIntegrationStartsWithoutDataSourceOrDatabaseInfrastructure() {
        start(NoDataSourceApplication.class, false);
        assertTrue(context.getBeansOfType(DataSource.class).isEmpty());
        assertTrue(context.getBeansOfType(SqlSessionFactory.class).isEmpty());
        assertTrue(context.getBeansOfType(SqlSessionTemplate.class).isEmpty());
        assertTrue(context.getBeansOfType(PlatformTransactionManager.class).isEmpty());
    }

    @Test
    public void enabledIntegrationRejectsMissingDataSource() {
        BeansException failure = assertThrows(BeansException.class,
            () -> start(NoDataSourceApplication.class, true));
        StringBuilder messages = new StringBuilder();
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            messages.append(cause.getMessage()).append('\n');
        }
        assertTrue(messages.toString().contains(DataSource.class.getName()));
    }

    private void start(Class<?> application, boolean enabled) {
        context = SpringApplication.run(application,
            "--spring.main.web-application-type=none",
            "--tinybatis.enabled=" + enabled,
            "--test.datasource.url=" + url);
    }

    private int countRows(long id) throws Exception {
        try (var statement = observer.prepareStatement("SELECT COUNT(*) FROM users WHERE id = ?")) {
            statement.setLong(1, id);
            try (var result = statement.executeQuery()) {
                assertTrue(result.next());
                return result.getInt(1);
            }
        }
    }

    public static class DataSourceConfiguration implements ApplicationContextAware {
        private Environment environment;
        @Override public void setApplicationContext(ApplicationContext context) {
            environment = context.getEnvironment();
        }
        @Bean public DataSource dataSource() {
            JdbcDataSource source = new JdbcDataSource();
            source.setURL(environment.getProperty("test.datasource.url"));
            source.setUser("sa");
            source.setPassword("");
            return source;
        }
    }

    @EnableAutoConfiguration
    @Import(DataSourceConfiguration.class)
    @MapperScan(basePackages = MAPPERS, sqlSessionTemplateRef = "sqlSessionTemplate")
    public static class MapperApplication {}

    @EnableTransactionManagement
    @Import(MapperApplication.class)
    public static class ServiceApplication {
        @Bean public UserService userService(UserMapper mapper) { return new UserService(mapper); }
    }

    @Import(MapperApplication.class)
    public static class CustomInfrastructure {
        private SqlSessionFactoryBean factory;
        private TrackingTemplate template;
        private DataSourceTransactionManager manager;

        @Bean("sqlSessionFactory") public SqlSessionFactoryBean customFactory(DataSource source) {
            factory = new SqlSessionFactoryBean();
            factory.setDataSource(source);
            return factory;
        }
        @Bean("sqlSessionTemplate") public TrackingTemplate customTemplate(SqlSessionFactory factory) {
            template = new TrackingTemplate(factory);
            return template;
        }
        @Bean("transactionManager") public DataSourceTransactionManager customManager(DataSource source) {
            manager = new DataSourceTransactionManager();
            manager.setDataSource(source);
            return manager;
        }
    }

    @EnableAutoConfiguration public static class NoDataSourceApplication {}

    public interface UserOperations {
        void add(long id, String name);
        void addThenFail(long id, String name);
    }
    public static class UserService implements UserOperations {
        private final UserMapper mapper;
        public UserService(UserMapper mapper) { this.mapper = mapper; }
        @Override @Transactional public void add(long id, String name) { mapper.insert(id, name); }
        @Override @Transactional public void addThenFail(long id, String name) {
            mapper.insert(id, name);
            throw new IllegalStateException("rollback");
        }
    }
    public static class TrackingTemplate extends SqlSessionTemplate {
        private int mapperCreations;
        public TrackingTemplate(SqlSessionFactory factory) { super(factory); }
        @Override public <T> T getMapper(Class<T> type) {
            mapperCreations++;
            return super.getMapper(type);
        }
    }
}
