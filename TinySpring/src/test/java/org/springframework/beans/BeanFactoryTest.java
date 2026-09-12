package org.springframework.beans;

import org.junit.Before;
import org.junit.Test;
import org.springframework.TargetObj;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import static org.junit.Assert.*;

public class BeanFactoryTest {
    private DefaultListableBeanFactory beanFactory;

    @Before
    public void setUp() {
        beanFactory = new DefaultListableBeanFactory();
    }

    @Test
    public void shouldCreateBeanFromRegisteredDefinition() throws Exception {
        beanFactory.registerBeanDefinition("testService", new BeanDefinition(TargetObj.class));
        TargetObj bean = (TargetObj) beanFactory.getBean("testService");
        assertNotNull(bean);
        // Registering a class does not copy state from an existing object.
        assertNull(bean.getName());
    }

    @Test
    public void shouldReturnSameInstanceForRepeatedLookup() throws Exception {
        beanFactory.registerBeanDefinition("testService", new BeanDefinition(TargetObj.class));
        assertNull(beanFactory.getSingleton("testService"));
        TargetObj first = (TargetObj) beanFactory.getBean("testService");
        first.setName("updated");
        assertSame(first, beanFactory.getBean("testService"));
        assertSame(first, beanFactory.getSingleton("testService"));
        assertEquals("updated", ((TargetObj) beanFactory.getBean("testService")).getName());
    }

    @Test
    public void shouldKeepDifferentBeanNamesIndependent() throws Exception {
        beanFactory.registerBeanDefinition("first", new BeanDefinition(TargetObj.class));
        beanFactory.registerBeanDefinition("second", new BeanDefinition(TargetObj.class));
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
