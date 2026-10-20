package org.springframework.context.support;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextClosedEvent;

import static org.junit.Assert.*;

public class ApplicationContextShutdownTest {
    private static final AtomicInteger destructions = new AtomicInteger();
    private static final AtomicInteger closeEvents = new AtomicInteger();
    private static final IllegalStateException startupFailure = new IllegalStateException("startup failed");
    private static final IllegalStateException listenerFailure = new IllegalStateException("listener failed");
    private static boolean failListener;
    private static boolean failDestroy;

    @Before
    public void reset() {
        destructions.set(0);
        closeEvents.set(0);
        failListener = false;
        failDestroy = false;
    }

    @Test
    public void unrefreshedContextCanBeClosedRepeatedly() {
        TestContext context = new TestContext(null);
        context.close();
        context.close();
        assertEquals(0, closeEvents.get());
        assertEquals(0, destructions.get());
    }

    @Test
    public void repeatedCloseWithRepeatedHookRegistrationDestroysOnlyOnce() {
        TestContext context = new TestContext(null);
        context.refresh();
        context.registerShutdownHook();
        context.registerShutdownHook();
        context.close();
        context.close();
        assertEquals(1, closeEvents.get());
        assertEquals(1, destructions.get());
        assertNull(context.getBeanFactory().getSingleton("resource"));
    }

    @Test
    public void concurrentCloseDestroysOnlyOnce() throws Exception {
        TestContext context = new TestContext(null);
        context.refresh();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            java.util.concurrent.Callable<Void> close = () -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                context.close();
                return null;
            };
            Future<Void> first = executor.submit(close);
            Future<Void> second = executor.submit(close);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            first.get(5, TimeUnit.SECONDS);
            second.get(5, TimeUnit.SECONDS);
            assertEquals(1, closeEvents.get());
            assertEquals(1, destructions.get());
        } finally {
            start.countDown();
            executor.shutdownNow();
            context.close();
        }
    }

    @Test
    public void listenerFailureStillDestroysBeansAndRetainsDestroyFailure() {
        TestContext context = new TestContext(null);
        context.refresh();
        failListener = true;
        failDestroy = true;
        assertSame(listenerFailure, assertThrows(IllegalStateException.class, context::close));
        assertEquals(1, destructions.get());
        assertEquals(1, listenerFailure.getSuppressed().length);
        assertTrue(listenerFailure.getSuppressed()[0] instanceof BeansException);
        context.close();
        assertEquals(1, closeEvents.get());
        assertEquals(1, destructions.get());
    }

    @Test
    public void loadingFailureCleansAlreadyCreatedBeansWithoutCloseEvent() {
        assertFailedRefreshCleansResources("load");
    }

    @Test
    public void failureBeforeEventInitializationCleansAlreadyCreatedBeans() {
        assertFailedRefreshCleansResources("beforeEvents");
    }

    @Test
    public void failureAfterEventInitializationDoesNotPublishSuccessfulContextCloseEvent() {
        assertFailedRefreshCleansResources("finish");
    }

    @Test
    public void refreshFailureRemainsPrimaryWhenCleanupAlsoFails() {
        failDestroy = true;
        TestContext context = new TestContext("beforeEvents");
        assertSame(startupFailure, assertThrows(IllegalStateException.class, context::refresh));
        assertEquals(1, startupFailure.getSuppressed().length);
        assertTrue(startupFailure.getSuppressed()[0] instanceof BeansException);
        assertEquals(1, destructions.get());
        context.close();
        assertEquals(1, destructions.get());
    }

    @Test
    public void refreshingActiveContextReleasesPreviousBeans() {
        TestContext context = new TestContext(null);
        context.refresh();
        Object original = context.getBean("resource");
        context.refresh();
        try {
            assertEquals(1, destructions.get());
            assertNotSame(original, context.getBean("resource"));
        } finally {
            context.close();
        }
        assertEquals(2, destructions.get());
        assertEquals(2, closeEvents.get());
    }

    private void assertFailedRefreshCleansResources(String stage) {
        TestContext context = new TestContext(stage);
        assertSame(startupFailure, assertThrows(IllegalStateException.class, context::refresh));
        assertEquals(1, destructions.get());
        assertEquals(0, closeEvents.get());
        assertNull(context.getBeanFactory().getSingleton("resource"));
        context.close();
        assertEquals(1, destructions.get());
    }

    private static class TestContext extends AbstractRefreshableApplicationContext {
        private final String failureStage;
        TestContext(String failureStage) { this.failureStage = failureStage; }

        @Override
        protected void loadBeanDefinitions(DefaultListableBeanFactory factory) {
            factory.registerBeanDefinition("resource", new BeanDefinition(Resource.class));
            factory.getBean("resource");
            if ("load".equals(failureStage)) throw startupFailure;
            factory.registerBeanDefinition("listener", new BeanDefinition(CloseListener.class));
        }

        @Override
        protected void invokeBeanFactoryPostProcessors(ConfigurableListableBeanFactory factory) {
            super.invokeBeanFactoryPostProcessors(factory);
            if ("beforeEvents".equals(failureStage)) throw startupFailure;
        }

        @Override
        protected void finishBeanFactoryInitialization(ConfigurableListableBeanFactory factory) {
            super.finishBeanFactoryInitialization(factory);
            if ("finish".equals(failureStage)) throw startupFailure;
        }
    }

    public static class Resource implements DisposableBean {
        @Override
        public void destroy() {
            destructions.incrementAndGet();
            if (failDestroy) throw new IllegalStateException("destroy failed");
        }
    }

    public static class CloseListener implements ApplicationListener<ContextClosedEvent> {
        @Override
        public void onApplicationEvent(ContextClosedEvent event) {
            closeEvents.incrementAndGet();
            if (failListener) throw listenerFailure;
        }
    }
}
