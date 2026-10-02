package org.springframework.beans.factory.support;

import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.config.BeanDefinition;

import static org.junit.Assert.*;

public class BeanCreationFailureTest {
    public static class InitializationBean implements BeanFactoryAware, InitializingBean {
        private BeanFactory beanFactory;
        private AttemptState state;

        @Override
        public void setBeanFactory(BeanFactory beanFactory) {
            this.beanFactory = beanFactory;
        }

        @Override
        public void afterPropertiesSet() {
            state = beanFactory.getBean("state", AttemptState.class);
            // Expose the early reference, moving it from the third cache to the second.
            Object early = beanFactory.getBean("subject");
            assertSame(this, early);
            if (state.attempts++ == 0) {
                state.failedInstance = this;
                throw state.failure;
            }
        }
    }

    public static class AttemptState {
        int attempts;
        Object failedInstance;
        final IllegalStateException failure = new IllegalStateException("initialization failed");
    }

    @Test
    public void initializationFailureClearsExposedEarlyReferenceAndAllowsFreshRetry() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        AttemptState state = new AttemptState();
        factory.addSingleton("state", state);
        factory.registerBeanDefinition("subject", new BeanDefinition(InitializationBean.class));

        BeansException error = assertThrows(BeansException.class, () -> factory.getBean("subject"));
        Throwable cause = error;
        while (cause.getCause() != null) cause = cause.getCause();
        assertSame(state.failure, cause);
        assertFalse(factory.singletonObjects.containsKey("subject"));
        assertFalse(factory.earlySingletonObjects.containsKey("subject"));
        assertFalse(factory.singletonFactories.containsKey("subject"));
        assertNull(factory.getSingleton("subject"));
        assertTrue(factory.containsBeanDefinition("subject"));
        assertSame(state, factory.getBean("state"));

        Object retried = factory.getBean("subject");
        assertNotSame(state.failedInstance, retried);
        assertEquals(2, state.attempts);
        assertSame(retried, factory.getSingleton("subject"));
        assertSame(retried, factory.getBean("subject"));
    }
}
