package org.springframework.context.support;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import org.springframework.beans.PropertyValue;
import org.springframework.beans.PropertyValues;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanReference;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.testfixture.beans.LazyBean;

import static org.junit.Assert.*;

public class LazyInitializationTest {
    private ClassPathXmlApplicationContext context;

    @Before
    public void setUp() {
        LazyBean.resetCounts();
    }

    @After
    public void tearDown() {
        try {
            closeContext();
        } finally {
            LazyBean.resetCounts();
        }
    }

    @Test
    public void shouldSkipLazyBeanButCreateDefaultAndExplicitEagerBeansOnRefresh() {
        openContext();
        DefaultListableBeanFactory factory = context.getBeanFactory();

        assertTrue(factory.getBeanDefinition("lazyBean").isLazyInit());
        assertFalse(factory.getBeanDefinition("defaultEagerBean").isLazyInit());
        assertFalse(factory.getBeanDefinition("explicitEagerBean").isLazyInit());
        assertNotNull(factory.getSingleton("defaultEagerBean"));
        assertNotNull(factory.getSingleton("explicitEagerBean"));
        assertNull(factory.getSingleton("lazyBean"));
        assertEquals(0, LazyBean.getConstructionCount());
        assertEquals(0, LazyBean.getInitializationCount());

        // 再次预实例化也不应主动创建懒加载 Bean。
        factory.preInstantiateSingletons();
        assertEquals(0, LazyBean.getConstructionCount());
    }

    @Test
    public void shouldConstructInjectAndInitializeLazySingletonOnlyOnFirstLookup() {
        openContext();
        assertEquals(0, LazyBean.getConstructionCount());

        LazyBean first = context.getBean("lazyBean", LazyBean.class);

        assertEquals("created-on-demand", first.getName());
        assertTrue(first.isInitialized());
        assertEquals(1, LazyBean.getConstructionCount());
        assertEquals(1, LazyBean.getInitializationCount());
        assertSame(first, context.getBean("lazyBean"));
        assertSame(first, context.getBean(LazyBean.class));
        assertSame(first, context.getBeanFactory().getSingleton("lazyBean"));
        assertEquals(1, LazyBean.getConstructionCount());
        assertEquals(1, LazyBean.getInitializationCount());
    }

    @Test
    public void shouldNotConstructOrDestroyUnusedLazyBeanWhenContextCloses() {
        openContext();

        closeContext();

        assertEquals(0, LazyBean.getConstructionCount());
        assertEquals(0, LazyBean.getInitializationCount());
        assertEquals(0, LazyBean.getDestructionCount());
    }

    @Test
    public void shouldDestroyLazySingletonIfItWasCreatedBeforeContextCloses() {
        openContext();
        context.getBean("lazyBean");
        assertEquals(0, LazyBean.getDestructionCount());

        closeContext();

        assertEquals(1, LazyBean.getConstructionCount());
        assertEquals(1, LazyBean.getDestructionCount());
    }

    @Test
    public void shouldCreateLazyDependencyWhenAnEagerBeanNeedsIt() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        BeanDefinition dependencyDefinition = new BeanDefinition(LazyBean.class);
        dependencyDefinition.setLazyInit(true);
        factory.registerBeanDefinition("dependency", dependencyDefinition);

        PropertyValues properties = new PropertyValues();
        properties.addPropertyValue(new PropertyValue("dependency", new BeanReference("dependency")));
        factory.registerBeanDefinition("eagerBean", new BeanDefinition(LazyBean.class, properties));

        try {
            assertEquals(0, LazyBean.getConstructionCount());
            factory.preInstantiateSingletons();

            // lazyInit 只跳过主动预实例化；普通属性注入仍会立即获取依赖。
            LazyBean eager = (LazyBean) factory.getSingleton("eagerBean");
            LazyBean dependency = (LazyBean) factory.getSingleton("dependency");
            assertNotNull(eager);
            assertNotNull(dependency);
            assertSame(dependency, eager.getDependency());
            assertTrue(eager.isInitialized());
            assertTrue(dependency.isInitialized());
            assertEquals(2, LazyBean.getConstructionCount());
            assertEquals(2, LazyBean.getInitializationCount());
        } finally {
            factory.destroySingletons();
        }
    }

    @Test
    public void shouldKeepPrototypeScopeWhenLazyInitIsEnabled() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        BeanDefinition definition = new BeanDefinition(LazyBean.class);
        definition.setLazyInit(true);
        definition.setScope(BeanDefinition.SCOPE_PROTOTYPE);
        factory.registerBeanDefinition("prototype", definition);

        factory.preInstantiateSingletons();
        assertEquals(0, LazyBean.getConstructionCount());

        Object first = factory.getBean("prototype");
        Object second = factory.getBean("prototype");

        assertNotSame(first, second);
        assertEquals(2, LazyBean.getConstructionCount());
        assertEquals(2, LazyBean.getInitializationCount());
        assertNull(factory.getSingleton("prototype"));
    }

    private void openContext() {
        context = new ClassPathXmlApplicationContext("classpath:context/lazy-initialization.xml");
    }

    private void closeContext() {
        if (context != null) {
            context.close();
            context = null;
        }
    }
}
