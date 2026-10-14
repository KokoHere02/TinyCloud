package org.springframework.transaction.interceptor;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collection;
import java.util.UUID;

import javax.sql.DataSource;

import net.sf.cglib.proxy.Factory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.springframework.aop.DefaultAdvisorAutoProxyCreator;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.PropertyValues;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanReference;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.ConnectionHolder;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.Assert.*;

/** Container discovery, annotation matching and real JDBC completion, for both proxy modes. */
@RunWith(Parameterized.class)
public class TransactionalAutoProxyIntegrationTest {
    @Parameterized.Parameters(name = "proxyTargetClass={0}")
    public static Collection<Object[]> proxyModes() {
        return Arrays.asList(new Object[][] {{false}, {true}});
    }

    private final boolean proxyTargetClass;
    private JdbcDataSource dataSource;
    private DefaultListableBeanFactory beanFactory;
    private Service service;

    public TransactionalAutoProxyIntegrationTest(boolean proxyTargetClass) {
        this.proxyTargetClass = proxyTargetClass;
    }

    @Before
    public void setUp() throws Exception {
        assertTrue(TransactionSynchronizationManager.getResourceMap().isEmpty());
        assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
        dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:tx_proxy_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        try (Connection connection = dataSource.getConnection()) {
            connection.createStatement().execute("create table entries (id int primary key)");
        }

        beanFactory = new DefaultListableBeanFactory();
        TransactionInterceptor interceptor = new TransactionInterceptor(
                new AnnotationTransactionAttributeSource(), new DataSourceTransactionManager(dataSource));
        // The container creates and initializes the advisor via setter injection.
        PropertyValues advisorProperties = new PropertyValues();
        advisorProperties.addPropertyValue(new PropertyValue("advice", interceptor));
        beanFactory.registerBeanDefinition("transactionAdvisor",
                new BeanDefinition(TransactionAttributeSourceAdvisor.class, advisorProperties));

        DefaultAdvisorAutoProxyCreator creator = new DefaultAdvisorAutoProxyCreator();
        creator.setBeanFactory(beanFactory);
        creator.setProxyTargetClass(proxyTargetClass);
        beanFactory.addBeanPostProcessor(creator);
        registerService("inner", InnerService.class, false);
        registerService("service", ServiceImpl.class, true);
        registerService("classService", ClassAnnotatedService.class, false);
        registerService("propagationService", PropagationService.class, false);
        beanFactory.registerBeanDefinition("plainBean", new BeanDefinition(PlainBean.class));
        service = beanFactory.getBean(Service.class);
    }

    private void registerService(String name, Class<?> type, boolean injectInner) {
        PropertyValues properties = new PropertyValues();
        properties.addPropertyValue(new PropertyValue("dataSource", dataSource));
        if (injectInner) properties.addPropertyValue(new PropertyValue("inner", new BeanReference("inner")));
        beanFactory.registerBeanDefinition(name, new BeanDefinition(type, properties));
    }

    @After
    public void tearDown() throws Exception {
        try {
            assertTrue("Transaction resources must be unbound", TransactionSynchronizationManager.getResourceMap().isEmpty());
            assertFalse("Synchronization must be cleared", TransactionSynchronizationManager.isSynchronizationActive());
        } finally {
            // Clean up even if an assertion fails, so later cases remain independent.
            for (Object key : TransactionSynchronizationManager.getResourceMap().keySet().toArray()) {
                Object holder = TransactionSynchronizationManager.unbindResourceIfPossible(key);
                if (holder instanceof org.springframework.jdbc.datasource.ConnectionHolder connectionHolder) {
                    connectionHolder.getConnection().close();
                }
            }
            if (TransactionSynchronizationManager.isSynchronizationActive()) TransactionSynchronizationManager.clearSynchronization();
            if (dataSource != null) {
                try (Connection connection = dataSource.getConnection()) {
                    connection.createStatement().execute("shutdown");
                }
            }
        }
    }

    @Test
    public void containerReturnsSingletonProxyAndLeavesInfrastructureAndPlainBeanUnproxied() {
        assertSame(service, beanFactory.getBean("service"));
        assertSame(service, beanFactory.getBean(Service.class));
        if (proxyTargetClass) assertTrue(service instanceof Factory);
        else assertTrue(Proxy.isProxyClass(service.getClass()));
        TransactionAttributeSourceAdvisor advisor = beanFactory.getBean(TransactionAttributeSourceAdvisor.class);
        assertEquals(TransactionAttributeSourceAdvisor.class, advisor.getClass());
        assertEquals(TransactionInterceptor.class, advisor.getAdvice().getClass());
        assertEquals(PlainBean.class, beanFactory.getBean("plainBean").getClass());
    }

    @Test
    public void successfulMethodCommits() throws Exception {
        assertEquals("saved", service.save());
        assertEquals(1, count(dataSource));
    }

    @Test
    public void runtimeExceptionRollsBackAndPreservesOriginalException() {
        IllegalStateException failure = new IllegalStateException("business failure");
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.fail(failure)));
        assertEquals(0, count(dataSource));
    }

    @Test
    public void errorRollsBack() {
        AssertionError failure = new AssertionError("business error");
        assertSame(failure, assertThrows(AssertionError.class, () -> service.fail(failure)));
        assertEquals(0, count(dataSource));
    }

    @Test
    public void checkedExceptionCommitsByDefault() {
        Exception failure = new Exception("checked failure");
        assertSame(failure, assertThrows(Exception.class, () -> service.fail(failure)));
        assertEquals(1, count(dataSource));
    }

    @Test
    public void rollbackForRollsBackCheckedException() {
        Exception failure = new Exception("checked rollback");
        assertSame(failure, assertThrows(Exception.class, () -> service.checkedRollback(failure)));
        assertEquals(0, count(dataSource));
    }

    @Test
    public void noRollbackForCommitsRuntimeException() {
        IllegalArgumentException failure = new IllegalArgumentException("no rollback");
        assertSame(failure, assertThrows(IllegalArgumentException.class, () -> service.runtimeCommit(failure)));
        assertEquals(1, count(dataSource));
    }

    @Test
    public void unannotatedMethodOnProxyDoesNotStartTransaction() throws Exception {
        service.plain();
        assertEquals(1, count(dataSource));
    }

    @Test
    public void classAnnotationStartsTransaction() throws Exception {
        beanFactory.getBean(ClassService.class).save();
        assertEquals(1, count(dataSource));
    }

    @Test
    public void methodRuleOverridesClassRule() {
        ClassService classService = beanFactory.getBean(ClassService.class);
        Exception failure = new Exception("method overrides class rollbackFor");
        assertSame(failure, assertThrows(Exception.class, () -> classService.fail(failure)));
        assertEquals(1, count(dataSource));
    }

    @Test
    public void crossBeanRequiredSharesConnectionAndCommitsTogether() throws Exception {
        service.nested(false);
        assertEquals(2, count(dataSource));
    }

    @Test
    public void caughtInnerFailureStillRollsBackOuterTransaction() {
        assertThrows(UnexpectedRollbackException.class, () -> service.nested(true));
        assertEquals(0, count(dataSource));
    }

    private static int count(DataSource source) {
        // An independent connection proves visibility only after physical commit.
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("select count(*) from entries");
             ResultSet result = statement.executeQuery()) {
            result.next();
            return result.getInt(1);
        } catch (SQLException exception) {
            throw new AssertionError(exception);
        }
    }

    @Test
    public void mandatoryProxyRejectsCallWithoutTransactionBeforeBusinessWrites() {
        PropagationCalls calls = beanFactory.getBean(PropagationCalls.class);
        assertThrows(TransactionException.class, calls::mandatory);
        assertEquals(0, count(dataSource));
    }

    @Test
    public void mandatoryAndSupportsProxiesParticipateInOuterTransaction() throws Exception {
        DataSourceTransactionManager manager = new DataSourceTransactionManager(dataSource);
        PropagationCalls calls = beanFactory.getBean(PropagationCalls.class);
        TransactionStatus outer = manager.getTransaction();
        calls.mandatory();
        calls.supports();
        assertEquals(0, count(dataSource));
        manager.commit(outer);
        assertEquals(2, count(dataSource));
    }

    @Test
    public void neverProxyRejectsExistingTransactionAndPreservesOuter() throws Exception {
        DataSourceTransactionManager manager = new DataSourceTransactionManager(dataSource);
        TransactionStatus outer = manager.getTransaction();
        Object holder = TransactionSynchronizationManager.getResource(dataSource);
        assertThrows(TransactionException.class, () -> beanFactory.getBean(PropagationCalls.class).never());
        assertSame(holder, TransactionSynchronizationManager.getResource(dataSource));
        assertFalse(outer.isRollbackOnly());
        manager.commit(outer);
        assertEquals(0, count(dataSource));
    }

    @Test
    public void neverAndSupportsWithoutTransactionAutoCommitWrites() throws Exception {
        PropagationCalls calls = beanFactory.getBean(PropagationCalls.class);
        calls.never();
        calls.supports();
        assertEquals(2, count(dataSource));
    }

    @Test
    public void notSupportedProxyKeepsWritesAfterOuterRollback() throws Exception {
        assertNotSupportedProxyRestoration(false);
    }

    @Test
    public void notSupportedBusinessExceptionRestoresOuterAndKeepsAutoCommittedWrite() throws Exception {
        assertNotSupportedProxyRestoration(true);
    }

    private void assertNotSupportedProxyRestoration(boolean fail) throws Exception {
        DataSourceTransactionManager manager = new DataSourceTransactionManager(dataSource);
        TransactionStatus outer = manager.getTransaction();
        ConnectionHolder holder = (ConnectionHolder) TransactionSynchronizationManager.getResource(dataSource);
        try (var statement = holder.getConnection().createStatement()) {
            statement.executeUpdate("INSERT INTO entries VALUES (1)");
        }
        PropagationCalls calls = beanFactory.getBean(PropagationCalls.class);
        if (fail) assertThrows(IllegalStateException.class, () -> calls.notSupported(true));
        else calls.notSupported(false);
        assertSame(holder, TransactionSynchronizationManager.getResource(dataSource));
        assertTrue(TransactionSynchronizationManager.isSynchronizationActive());
        assertFalse(outer.isRollbackOnly());
        assertEquals(1, count(dataSource));
        manager.rollback(outer);
        assertEquals(1, count(dataSource));
    }

    public interface PropagationCalls {
        void mandatory() throws SQLException;
        void never() throws SQLException;
        void supports() throws SQLException;
        void notSupported(boolean fail) throws SQLException;
    }

    public static class PropagationService extends JdbcService implements PropagationCalls {
        @Transactional(propagation = Propagation.MANDATORY)
        public void mandatory() throws SQLException { insert(7, true); }
        @Transactional(propagation = Propagation.NEVER)
        public void never() throws SQLException { insert(8, false); }
        @Transactional(propagation = Propagation.SUPPORTS)
        public void supports() throws SQLException {
            insert(9, TransactionSynchronizationManager.isSynchronizationActive());
        }
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        public void notSupported(boolean fail) throws SQLException {
            insert(10, false);
            if (fail) throw new IllegalStateException("nontransactional business failure");
        }
    }

    public interface Service {
        String save() throws SQLException;
        void fail(Throwable failure) throws Throwable;
        void checkedRollback(Exception failure) throws Exception;
        void runtimeCommit(IllegalArgumentException failure) throws SQLException;
        void plain() throws SQLException;
        void nested(boolean fail) throws SQLException;
    }

    public static class JdbcService {
        private DataSource dataSource;
        public void setDataSource(DataSource dataSource) { this.dataSource = dataSource; }

        protected Connection insert(int id, boolean transactional) throws SQLException {
            assertEquals(transactional, TransactionSynchronizationManager.isSynchronizationActive());
            Connection connection = DataSourceUtils.getConnection(dataSource);
            try {
                assertEquals(transactional, DataSourceUtils.isConnectionTransactional(connection, dataSource));
                assertEquals(!transactional, connection.getAutoCommit());
                try (PreparedStatement statement = connection.prepareStatement("insert into entries values (?)")) {
                    statement.setInt(1, id);
                    statement.executeUpdate();
                }
                if (transactional) assertEquals("Uncommitted writes must be invisible", 0, count(dataSource));
                return connection;
            } finally {
                DataSourceUtils.releaseConnection(connection, dataSource);
            }
        }
    }

    public static class ServiceImpl extends JdbcService implements Service {
        private Inner inner;
        public void setInner(Inner inner) { this.inner = inner; }
        @Transactional
        public String save() throws SQLException { insert(1, true); return "saved"; }
        @Transactional
        public void fail(Throwable failure) throws Throwable { insert(1, true); throw failure; }
        @Transactional(rollbackFor = Exception.class)
        public void checkedRollback(Exception failure) throws Exception { insert(1, true); throw failure; }
        @Transactional(noRollbackFor = IllegalArgumentException.class)
        public void runtimeCommit(IllegalArgumentException failure) throws SQLException { insert(1, true); throw failure; }
        public void plain() throws SQLException { insert(1, false); }
        @Transactional
        public void nested(boolean fail) throws SQLException {
            Connection outer = insert(1, true);
            try { inner.save(outer, fail); }
            catch (IllegalStateException expected) {
                assertTrue(fail);
                assertEquals("inner failure", expected.getMessage());
            }
            assertFalse("Inner completion must leave outer connection open", outer.isClosed());
            assertTrue(TransactionSynchronizationManager.isSynchronizationActive());
        }
    }

    public interface Inner { void save(Connection outer, boolean fail) throws SQLException; }
    public static class InnerService extends JdbcService implements Inner {
        @Transactional
        public void save(Connection outer, boolean fail) throws SQLException {
            assertSame("REQUIRED must reuse outer JDBC connection", outer, insert(2, true));
            if (fail) throw new IllegalStateException("inner failure");
        }
    }

    public interface ClassService {
        void save() throws SQLException;
        void fail(Exception failure) throws Exception;
    }
    @Transactional(rollbackFor = Exception.class)
    public static class ClassAnnotatedService extends JdbcService implements ClassService {
        public void save() throws SQLException { insert(1, true); }
        @Transactional(noRollbackFor = Exception.class)
        public void fail(Exception failure) throws Exception { insert(1, true); throw failure; }
    }
    public static class PlainBean { }
}
