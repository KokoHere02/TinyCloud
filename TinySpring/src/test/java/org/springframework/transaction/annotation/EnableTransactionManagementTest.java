package org.springframework.transaction.annotation;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import javax.sql.DataSource;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.aop.DefaultAdvisorAutoProxyCreator;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.interceptor.TransactionAttributeSourceAdvisor;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.Assert.*;

/** Starts the complete annotation-driven container without manually registering transaction infrastructure. */
public class EnableTransactionManagementTest {
    private AnnotationConfigApplicationContext context;
    private DataSource dataSource;
    private Service service;

    @Before
    public void setUp() throws Exception {
        context = new AnnotationConfigApplicationContext(new Class<?>[]{EnabledConfig.class});
        dataSource = context.getBean(DataSource.class);
        service = context.getBean(Service.class);
        try (Connection connection = dataSource.getConnection()) {
            connection.createStatement().execute("create table entries (id int primary key)");
        }
    }

    @After
    public void tearDown() throws Exception {
        try {
            assertTrue(TransactionSynchronizationManager.getResourceMap().isEmpty());
            assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
        } finally {
            try {
                if (dataSource != null) {
                    try (Connection connection = dataSource.getConnection()) {
                        connection.createStatement().execute("shutdown");
                    }
                }
            } finally {
                if (context != null) context.close();
            }
        }
    }

    @Test
    public void enableAnnotationRegistersInfrastructureAndCreatesSingletonProxy() {
        assertEquals(1, context.getBeansOfType(DefaultAdvisorAutoProxyCreator.class).size());
        assertEquals(1, context.getBeansOfType(AnnotationTransactionAttributeSource.class).size());
        TransactionInterceptor interceptor = context.getBean(TransactionInterceptor.class);
        assertSame(context.getBean(AnnotationTransactionAttributeSource.class), interceptor.getTransactionAttributeSource());
        assertSame(interceptor, context.getBean(TransactionAttributeSourceAdvisor.class).getAdvice());
        assertTrue(Proxy.isProxyClass(service.getClass()));
        assertSame(service, context.getBean("service"));
    }

    @Test
    public void successfulInvocationCommits() throws Exception {
        service.save();
        assertEquals(1, rowCount());
    }

    @Test
    public void runtimeFailureRollsBackAndPreservesException() throws Exception {
        IllegalStateException failure = new IllegalStateException("rollback");
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.fail(failure)));
        assertEquals(0, rowCount());
    }

    @Test
    public void rollbackForSupportsCheckedException() throws Exception {
        Exception failure = new Exception("checked rollback");
        assertSame(failure, assertThrows(Exception.class, () -> service.checkedFailure(failure)));
        assertEquals(0, rowCount());
    }

    @Test
    public void withoutEnableAnnotationTransactionalMethodRemainsUnproxied() throws Exception {
        AnnotationConfigApplicationContext plain =
            new AnnotationConfigApplicationContext(new Class<?>[]{BusinessConfig.class});
        DataSource source = plain.getBean(DataSource.class);
        try {
            try (Connection connection = source.getConnection()) {
                connection.createStatement().execute("create table entries (id int primary key)");
            }
            Service plainService = plain.getBean(Service.class);
            assertFalse(Proxy.isProxyClass(plainService.getClass()));
            IllegalStateException failure = new IllegalStateException("no transaction");
            assertSame(failure, assertThrows(IllegalStateException.class, () -> plainService.fail(failure)));
            try (Connection connection = source.getConnection();
                 ResultSet rows = connection.createStatement().executeQuery("select count(*) from entries")) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt(1));
            }
        } finally {
            try (Connection connection = source.getConnection()) {
                connection.createStatement().execute("shutdown");
            } finally {
                plain.close();
            }
        }
    }

    private int rowCount() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             ResultSet rows = connection.createStatement().executeQuery("select count(*) from entries")) {
            assertTrue(rows.next());
            return rows.getInt(1);
        }
    }

    @Configuration
    @EnableTransactionManagement
    public static class EnabledConfig extends BusinessConfig {}

    @Configuration
    public static class BusinessConfig {
        @Bean
        public DataSource dataSource() {
            JdbcDataSource source = new JdbcDataSource();
            source.setURL("jdbc:h2:mem:enable_tx_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
            return source;
        }

        @Bean
        public PlatformTransactionManager transactionManager(DataSource dataSource) throws Exception {
            return new DataSourceTransactionManager(dataSource);
        }

        @Bean
        public Service service(DataSource dataSource) { return new ServiceImpl(dataSource); }
    }

    public interface Service {
        void save() throws SQLException;
        void fail(IllegalStateException failure) throws SQLException;
        void checkedFailure(Exception failure) throws Exception;
    }

    public static class ServiceImpl implements Service {
        private final DataSource dataSource;
        public ServiceImpl(DataSource dataSource) { this.dataSource = dataSource; }

        @Transactional
        public void save() throws SQLException { insert(); }

        @Transactional
        public void fail(IllegalStateException failure) throws SQLException {
            insert();
            throw failure;
        }

        @Transactional(rollbackFor = Exception.class)
        public void checkedFailure(Exception failure) throws Exception {
            insert();
            throw failure;
        }

        private void insert() throws SQLException {
            Connection connection = DataSourceUtils.getConnection(dataSource);
            try {
                try (var statement = connection.prepareStatement("insert into entries values (1)")) {
                    statement.executeUpdate();
                }
            } finally {
                DataSourceUtils.releaseConnection(connection, dataSource);
            }
        }
    }
}
