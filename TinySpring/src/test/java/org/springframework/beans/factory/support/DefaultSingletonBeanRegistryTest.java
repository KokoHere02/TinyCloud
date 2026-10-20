package org.springframework.beans.factory.support;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.BeansException;

import static org.junit.Assert.*;

public class DefaultSingletonBeanRegistryTest {
    private DefaultSingletonBeanRegistry registry;

    @Before
    public void setUp() {
        registry = new DefaultSingletonBeanRegistry();
    }

    @Test
    public void shouldReturnNullForUnknownBean() {
        assertNull(registry.getSingleton("missing"));
        assertNull(registry.getSingleton("missing", false));
    }

    @Test
    public void shouldDeferFactoryInvocationUntilEarlyReferenceIsAllowed() {
        AtomicInteger calls = new AtomicInteger();
        Object bean = new Object();
        registry.addSingletonFactory("bean", () -> {
            calls.incrementAndGet();
            return bean;
        });

        // 注册三级工厂不会立即执行；false 也不会触发工厂。
        assertEquals(0, calls.get());
        assertNull(registry.getSingleton("bean", false));
        assertEquals(0, calls.get());
        assertTrue(registry.singletonFactories.containsKey("bean"));
        assertFalse(registry.earlySingletonObjects.containsKey("bean"));

        assertSame(bean, registry.getSingleton("bean"));
        assertEquals(1, calls.get());
    }

    @Test
    public void shouldMoveFactoryResultToSecondLevelAndReuseIt() {
        AtomicInteger calls = new AtomicInteger();
        registry.addSingletonFactory("bean", () -> {
            calls.incrementAndGet();
            return new Object();
        });

        Object earlyReference = registry.getSingleton("bean");

        assertSame(earlyReference, registry.earlySingletonObjects.get("bean"));
        assertFalse(registry.singletonFactories.containsKey("bean"));
        assertFalse(registry.singletonObjects.containsKey("bean"));
        assertSame(earlyReference, registry.getSingleton("bean"));
        // false 仍然能读取已经存在的二级引用。
        assertSame(earlyReference, registry.getSingleton("bean", false));
        assertEquals(1, calls.get());
    }

    @Test
    public void shouldPreferFirstLevelOverEarlyReferenceAndFactory() {
        Object completed = new Object();
        registry.addSingleton("bean", completed);
        // 人为放入低层条目，单独验证查找优先级。
        registry.earlySingletonObjects.put("bean", new Object());
        registry.addSingletonFactory("bean", () -> {
            throw new AssertionError("一级命中时不应执行三级工厂");
        });

        assertSame(completed, registry.getSingleton("bean"));
        assertSame(completed, registry.getSingleton("bean", false));
    }

    @Test
    public void shouldPreferSecondLevelOverFactory() {
        Object earlyReference = new Object();
        registry.earlySingletonObjects.put("bean", earlyReference);
        registry.addSingletonFactory("bean", () -> {
            throw new AssertionError("二级命中时不应执行三级工厂");
        });

        assertSame(earlyReference, registry.getSingleton("bean"));
        assertSame(earlyReference, registry.getSingleton("bean", false));
    }

    @Test
    public void shouldClearEarlyCachesWhenSingletonIsCompleted() {
        Object completed = new Object();
        registry.earlySingletonObjects.put("bean", completed);
        registry.addSingletonFactory("bean", () -> completed);
        registry.addSingletonFactory("other", Object::new);

        registry.addSingleton("bean", completed);

        assertSame(completed, registry.getSingleton("bean"));
        assertFalse(registry.earlySingletonObjects.containsKey("bean"));
        assertFalse(registry.singletonFactories.containsKey("bean"));
        assertTrue("清理不能影响其他 Bean", registry.singletonFactories.containsKey("other"));
    }

    @Test
    public void shouldRemoveAllCacheEntriesWithoutAffectingOtherBeans() {
        Object completed = new Object();
        registry.addSingleton("other", completed);
        registry.addSingleton("failed", new Object());
        registry.earlySingletonObjects.put("failed", new Object());
        registry.addSingletonFactory("failed", () -> {
            throw new AssertionError("Removal must not invoke the early reference factory");
        });

        registry.removeSingleton("failed");

        assertFalse(registry.singletonObjects.containsKey("failed"));
        assertFalse(registry.earlySingletonObjects.containsKey("failed"));
        assertFalse(registry.singletonFactories.containsKey("failed"));
        assertNull(registry.getSingleton("failed"));
        assertSame(completed, registry.getSingleton("other"));
    }

    @Test
    public void destroyFailuresDoNotPreventOtherCallbacksOrCacheCleanup() {
        AtomicInteger calls = new AtomicInteger();
        registry.addSingleton("completed", new Object());
        registry.earlySingletonObjects.put("early", new Object());
        registry.addSingletonFactory("factory", Object::new);
        registry.registerDisposableBean("firstFailure", () -> {
            calls.incrementAndGet();
            throw new IllegalStateException("first");
        });
        registry.registerDisposableBean("secondFailure", () -> {
            calls.incrementAndGet();
            throw new IllegalStateException("second");
        });
        registry.registerDisposableBean("healthy", calls::incrementAndGet);

        BeansException failure = assertThrows(BeansException.class, registry::destroySingletons);
        assertEquals(3, calls.get());
        assertEquals(1, failure.getSuppressed().length);
        assertTrue(registry.singletonObjects.isEmpty());
        assertTrue(registry.earlySingletonObjects.isEmpty());
        assertTrue(registry.singletonFactories.isEmpty());
        registry.destroySingletons();
        assertEquals(3, calls.get());
    }
}
