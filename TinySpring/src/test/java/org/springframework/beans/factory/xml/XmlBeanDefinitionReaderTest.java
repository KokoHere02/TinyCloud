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
    public void shouldInstantiateBeanWithoutIdOrName() {
        reader.loadBeanDefinitions(xml(
                "<bean class='org.springframework.testfixture.beans.Car'>"
                + "<property name='brand' value='porsche'/></bean>"));

        beanFactory.preInstantiateSingletons();

        assertEquals(1, beanFactory.getBeanDefinitionsName().length);
        String name = beanFactory.getBeanDefinitionsName()[0];
        assertNotNull(name);
        assertFalse(name.isBlank());
        Car car = beanFactory.getBean(Car.class);
        assertEquals("porsche", car.getBrand());
        assertSame(car, beanFactory.getBean(name));
    }

    @Test
    public void shouldKeepMultipleAnonymousBeansAcrossResources() {
        reader.loadBeanDefinitions(xml(
                "<bean class='org.springframework.testfixture.beans.Car'>"
                + "<property name='brand' value='first'/></bean>"));
        reader.loadBeanDefinitions(xml(
                "<bean id=' ' name=' ' class='org.springframework.testfixture.beans.Car'>"
                + "<property name='brand' value='second'/></bean>"));

        java.util.Map<String, Car> cars = beanFactory.getBeansOfType(Car.class);
        assertEquals(2, cars.size());
        assertEquals(java.util.Set.of("first", "second"), cars.values().stream()
                .map(Car::getBrand).collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    public void generatedNameShouldSkipExistingDefinitionAndAlias() {
        String base = Car.class.getName();
        reader.loadBeanDefinitions(xml("<bean id='" + base + "#0' class='"
                + Car.class.getName() + "'/>"));
        Object original = beanFactory.getBean(base + "#0");
        beanFactory.registerAlias(base + "#0", base + "#1");

        reader.loadBeanDefinitions(xml("<bean class='" + Car.class.getName() + "'/>"));

        assertEquals(2, beanFactory.getBeansOfType(Car.class).size());
        assertSame(original, beanFactory.getBean(base + "#0"));
        assertSame(original, beanFactory.getBean(base + "#1"));
        assertNotSame(original, beanFactory.getBean(base + "#2"));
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
