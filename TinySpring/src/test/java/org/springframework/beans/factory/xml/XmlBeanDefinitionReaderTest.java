package org.springframework.beans.factory.xml;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.testfixture.beans.Car;
import org.springframework.testfixture.beans.Person;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.xml.XmlBeanDefinitionReader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

import static org.junit.Assert.*;

public class XmlBeanDefinitionReaderTest {

    private DefaultListableBeanFactory beanFactory;
    private XmlBeanDefinitionReader reader;

    @Before
    public void setUp() {
        beanFactory = new DefaultListableBeanFactory();
        reader = new XmlBeanDefinitionReader(beanFactory);
    }

    @Test
    public void testXmlFile() throws Exception {
        reader.loadBeanDefinitions("classpath:beans/bean-definitions.xml");
        assertPersonAndCar();
    }

    @Test
    public void shouldLoadFromResource() throws Exception {
        reader.loadBeanDefinitions(new ClassPathResource("beans/bean-definitions.xml"));
        assertPersonAndCar();
    }

    @Test
    public void shouldLoadMultipleLocations() throws Exception {
        XmlBeanDefinitionReader customReader = new XmlBeanDefinitionReader(beanFactory,
                location -> xml("person.xml".equals(location)
                        ? "<bean id='person' class='org.springframework.testfixture.beans.Person'/>"
                        : "<bean id='car' class='org.springframework.testfixture.beans.Car'/>"));

        customReader.loadBeanDefinitions(new String[]{"person.xml", "car.xml"});

        assertTrue(beanFactory.getBean("person") instanceof Person);
        assertTrue(beanFactory.getBean("car") instanceof Car);
    }

    @Test
    public void shouldResolveReferenceWhoseNameDiffersFromProperty() throws Exception {
        reader.loadBeanDefinitions(xml(
                "<bean id='person' class='org.springframework.testfixture.beans.Person'>"
                + "<property name='car' ref='sportsCar'/></bean>"
                + "<bean id='sportsCar' class='org.springframework.testfixture.beans.Car'>"
                + "<property name='brand' value='porsche'/></bean>"));

        Person person = (Person) beanFactory.getBean("person");
        assertSame(beanFactory.getBean("sportsCar"), person.getCar());
        assertEquals("porsche", person.getCar().getBrand());
    }

    @Test
    public void shouldUseNameWhenIdIsAbsent() throws Exception {
        reader.loadBeanDefinitions(xml(
                "<bean name='namedCar' class='org.springframework.testfixture.beans.Car'/>"));

        assertTrue(beanFactory.getBean("namedCar") instanceof Car);
    }

    @Test
    public void shouldPreferIdOverName() throws Exception {
        reader.loadBeanDefinitions(xml(
                "<bean id='car' name='otherName' class='org.springframework.testfixture.beans.Car'/>"));

        assertTrue(beanFactory.getBean("car") instanceof Car);
        assertFalse(beanFactory.containsBeanDefinition("otherName"));
    }

    @Test
    public void shouldRejectDuplicateBeanWithoutReplacingOriginal() throws Exception {
        reader.loadBeanDefinitions(xml(
                "<bean id='car' class='org.springframework.testfixture.beans.Car'/>"));
        Object original = beanFactory.getBean("car");

        BeansException exception = assertThrows(BeansException.class,
                () -> reader.loadBeanDefinitions(xml(
                        "<bean id='car' class='org.springframework.testfixture.beans.Person'/>")));

        assertTrue(exception.getMessage().contains("Duplicate beanName"));
        assertSame(original, beanFactory.getBean("car"));
    }

    @Test
    public void shouldRejectUnknownClass() {
        BeansException exception = assertThrows(BeansException.class,
                () -> reader.loadBeanDefinitions(xml(
                        "<bean id='invalid' class='missing.type.NoSuchBean'/>")));

        assertTrue(exception.getMessage().contains("missing.type.NoSuchBean"));
        assertFalse(beanFactory.containsBeanDefinition("invalid"));
    }

    @Test
    public void shouldRejectPropertyWithoutName() {
        BeansException exception = assertThrows(BeansException.class,
                () -> reader.loadBeanDefinitions(xml(
                        "<bean id='car' class='org.springframework.testfixture.beans.Car'>"
                        + "<property value='porsche'/></bean>")));

        assertTrue(exception.getMessage().contains("name attribute"));
        assertFalse(beanFactory.containsBeanDefinition("car"));
    }

    @Test
    public void shouldReportMissingReferencedBeanOnLookup() {
        reader.loadBeanDefinitions(xml(
                "<bean id='person' class='org.springframework.testfixture.beans.Person'>"
                + "<property name='car' ref='missingCar'/></bean>"));

        BeansException exception = assertThrows(BeansException.class,
                () -> beanFactory.getBean("person"));
        Throwable cause = exception;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        assertTrue(cause.getMessage().contains("missingCar"));
        assertNull(beanFactory.getSingleton("person"));
    }

    private Resource xml(String beans) {
        byte[] bytes = ("<beans>" + beans + "</beans>").getBytes(StandardCharsets.UTF_8);
        return () -> new ByteArrayInputStream(bytes);
    }

    private void assertPersonAndCar() throws Exception {
        assertTrue(beanFactory.containsBeanDefinition("person"));
        assertTrue(beanFactory.containsBeanDefinition("car"));
        Person person = (Person) beanFactory.getBean("person");
        Car car = (Car) beanFactory.getBean("car");
        assertEquals("derek", person.getName());
        assertEquals("porsche", car.getBrand());
        assertSame(car, person.getCar());
        assertSame(person, beanFactory.getBean("person"));
    }
}
