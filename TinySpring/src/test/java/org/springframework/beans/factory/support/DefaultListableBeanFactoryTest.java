package org.springframework.beans.factory.support;

import org.springframework.beans.BeansException;

import org.junit.Before;
import org.junit.Test;
import org.springframework.testfixture.beans.SimpleBean;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import static org.junit.Assert.*;

public class DefaultListableBeanFactoryTest {
    private DefaultListableBeanFactory beanFactory;

    @Before
    public void setUp() {
        beanFactory = new DefaultListableBeanFactory();
    }

    @Test
    public void shouldCreateBeanFromRegisteredDefinition() throws Exception {
        beanFactory.registerBeanDefinition("testService", new BeanDefinition(SimpleBean.class));
        SimpleBean bean = (SimpleBean) beanFactory.getBean("testService");
        assertNotNull(bean);
        // Registering a class does not copy state from an existing object.
        assertNull(bean.getName());
    }

    @Test
    public void shouldReturnSameInstanceForRepeatedLookup() throws Exception {
        beanFactory.registerBeanDefinition("testService", new BeanDefinition(SimpleBean.class));
        assertNull(beanFactory.getSingleton("testService"));
        SimpleBean first = (SimpleBean) beanFactory.getBean("testService");
        first.setName("updated");
        assertSame(first, beanFactory.getBean("testService"));
        assertSame(first, beanFactory.getSingleton("testService"));
        assertEquals("updated", ((SimpleBean) beanFactory.getBean("testService")).getName());
    }

    @Test
    public void shouldKeepDifferentBeanNamesIndependent() throws Exception {
        beanFactory.registerBeanDefinition("first", new BeanDefinition(SimpleBean.class));
        beanFactory.registerBeanDefinition("second", new BeanDefinition(SimpleBean.class));
        assertNotSame(beanFactory.getBean("first"), beanFactory.getBean("second"));
    }

    @Test
    public void shouldThrowExceptionWhenBeanIsNotRegistered() {
        BeansException exception = assertThrows(BeansException.class,
                () -> beanFactory.getBean("missingBean"));
        assertTrue(exception.getMessage().contains("missingBean"));
    }

    @Test
    public void shouldPreserveConstructorFailureAndNotCacheFailedBean() {
        beanFactory.registerBeanDefinition("invalid", new BeanDefinition(NoDefaultConstructor.class));
        BeansException exception = assertThrows(BeansException.class,
                () -> beanFactory.getBean("invalid"));
        assertTrue(exception.getCause().getCause() instanceof NoSuchMethodException);
        assertNull(beanFactory.getSingleton("invalid"));
    }

    public static class NoDefaultConstructor {
        public NoDefaultConstructor(String name) {
        }
    }
}
