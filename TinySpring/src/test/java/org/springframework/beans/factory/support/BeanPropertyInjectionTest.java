package org.springframework.beans.factory.support;

import org.springframework.testfixture.beans.Car;
import org.springframework.testfixture.beans.Person;
import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.PropertyValues;

import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanReference;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import static org.junit.Assert.*;

public class BeanPropertyInjectionTest {
    private DefaultListableBeanFactory beanFactory;

    @Before
    public void setUp() {
        beanFactory = new DefaultListableBeanFactory();
    }

    @Test
    public void testPopulateBeanWithPropertyValues() throws Exception {
        registerPerson(false);
        Person person = (Person) beanFactory.getBean("person");
        assertEquals("derek", person.getName());
        assertEquals(Integer.valueOf(18), person.getAge());
        assertNull(person.getCar());
    }

    @Test
    public void testPopulateBeanWithBean() throws Exception {
        // Definitions may be registered in either order before lookup.
        registerPerson(true);
        PropertyValues properties = new PropertyValues();
        properties.addPropertyValue(new PropertyValue("brand", "porsche"));
        beanFactory.registerBeanDefinition("car", new BeanDefinition(Car.class, properties));
        Person person = (Person) beanFactory.getBean("person");
        assertEquals("derek", person.getName());
        assertEquals(Integer.valueOf(18), person.getAge());
        assertNotNull(person.getCar());
        assertEquals("porsche", person.getCar().getBrand());
        assertSame(beanFactory.getBean("car"), person.getCar());
        assertSame(person, beanFactory.getBean("person"));
    }

    @Test
    public void shouldUseLatestValueForDuplicateProperty() throws Exception {
        PropertyValues properties = new PropertyValues();
        properties.addPropertyValue(new PropertyValue("age", 18));
        properties.addPropertyValue(new PropertyValue("age", 20));
        beanFactory.registerBeanDefinition("person", new BeanDefinition(Person.class, properties));
        assertEquals(Integer.valueOf(20), ((Person) beanFactory.getBean("person")).getAge());
    }

    @Test
    public void shouldAllowEmptyPropertyValues() throws Exception {
        beanFactory.registerBeanDefinition("person", new BeanDefinition(Person.class, new PropertyValues()));
        Person person = (Person) beanFactory.getBean("person");
        assertNull(person.getName());
        assertNull(person.getAge());
        assertNull(person.getCar());
    }

    @Test
    public void shouldReportMissingDependencyAndAllowRetryAfterRegistration() throws Exception {
        registerPerson(true);
        BeansException exception = assertThrows(BeansException.class,
                () -> beanFactory.getBean("person"));
        Throwable cause = exception;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        assertTrue(cause instanceof BeansException);
        assertTrue(cause.getMessage().contains("car"));
        assertNull(beanFactory.getSingleton("person"));

        beanFactory.registerBeanDefinition("car", new BeanDefinition(Car.class));
        Person person = (Person) beanFactory.getBean("person");
        assertSame(beanFactory.getBean("car"), person.getCar());
    }

    private void registerPerson(boolean withCar) {
        PropertyValues properties = new PropertyValues();
        properties.addPropertyValue(new PropertyValue("name", "derek"));
        properties.addPropertyValue(new PropertyValue("age", 18));
        if (withCar) {
            properties.addPropertyValue(new PropertyValue("car", new BeanReference("car")));
        }
        beanFactory.registerBeanDefinition("person", new BeanDefinition(Person.class, properties));
    }
}
