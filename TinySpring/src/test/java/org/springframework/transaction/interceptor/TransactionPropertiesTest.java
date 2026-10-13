package org.springframework.transaction.interceptor;

import org.junit.Test;
import org.springframework.aop.TargetSource;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.junit.Assert.*;

public class TransactionPropertiesTest {
    @Test
    public void classPropertiesReachManagerThroughBothProxyModes() {
        for (boolean classProxy : new boolean[]{false, true}) {
            RecordingManager manager = new RecordingManager();
            Service service = proxy(manager, classProxy);
            assertEquals("class", service.classProperties());
            assertEquals(TransactionDefinition.PROPAGATION_REQUIRES_NEW, manager.definition.getPropagationBehavior());
            assertEquals(TransactionDefinition.ISOLATION_SERIALIZABLE, manager.definition.getIsolationLevel());
            assertTrue(manager.definition.isReadOnly());
            assertEquals(12, manager.definition.getTimeout());
            assertEquals(1, manager.commits);
            assertTrue(manager.status.isCompleted());
        }
    }

    @Test
    public void methodAnnotationOverridesAllClassProperties() {
        for (boolean classProxy : new boolean[]{false, true}) {
            RecordingManager manager = new RecordingManager();
            assertEquals("method", proxy(manager, classProxy).methodProperties());
            assertEquals(TransactionDefinition.PROPAGATION_NESTED, manager.definition.getPropagationBehavior());
            assertEquals(TransactionDefinition.ISOLATION_READ_COMMITTED, manager.definition.getIsolationLevel());
            assertFalse(manager.definition.isReadOnly());
            assertEquals(3, manager.definition.getTimeout());
        }
    }

    @Test
    public void methodDefaultPropertiesReplaceClassProperties() {
        RecordingManager manager = new RecordingManager();
        proxy(manager, false).defaults();
        assertEquals(TransactionDefinition.PROPAGATION_REQUIRED, manager.definition.getPropagationBehavior());
        assertEquals(TransactionDefinition.ISOLATION_DEFAULT, manager.definition.getIsolationLevel());
        assertFalse(manager.definition.isReadOnly());
        assertEquals(TransactionDefinition.TIMEOUT_DEFAULT, manager.definition.getTimeout());
    }

    private Service proxy(RecordingManager manager, boolean classProxy) {
        TransactionInterceptor interceptor = new TransactionInterceptor(new AnnotationTransactionAttributeSource(), manager);
        TransactionAttributeSourceAdvisor advisor = new TransactionAttributeSourceAdvisor(interceptor);
        advisor.afterPropertiesSet();
        ProxyFactory factory = new ProxyFactory();
        factory.setTargetSource(new TargetSource(new PropertyService()));
        factory.setProxyTargetClass(classProxy);
        factory.addAdvisor(advisor);
        return (Service) factory.getProxy();
    }

    public interface Service {
        String classProperties();
        String methodProperties();
        String defaults();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.SERIALIZABLE, readOnly = true, timeout = 12)
    public static class PropertyService implements Service {
        public String classProperties() { return "class"; }
        @Transactional(propagation = Propagation.NESTED, isolation = Isolation.READ_COMMITTED, timeout = 3)
        public String methodProperties() { return "method"; }
        @Transactional
        public String defaults() { return "default"; }
    }

    private static class RecordingManager implements PlatformTransactionManager {
        private TransactionDefinition definition;
        private SimpleTransactionStatus status;
        private int commits;
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            this.definition = definition;
            status = new SimpleTransactionStatus();
            return status;
        }
        public void commit(TransactionStatus status) { commits++; this.status.setCompleted(); }
        public void rollback(TransactionStatus status) { this.status.setCompleted(); }
    }
}
