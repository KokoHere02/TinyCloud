package org.springframework.context.support;

import org.junit.Assert;
import org.junit.Test;

import org.springframework.testfixture.beans.Car;
import org.springframework.testfixture.beans.Person;
import org.springframework.context.support.ClassPathXmlApplicationContext;

/**
 * @author hch
 * @date 2026/9/13
 */
public class ClassPathXmlApplicationContextTest {

	@Test
	public void testApplicationContext()  {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:context/application-context.xml");

		Person person = (Person) applicationContext.getBean("person");
		Assert.assertEquals("ivy", person.getName());

		Car car = (Car) applicationContext.getBean("car");
		Assert.assertEquals("car", car.getName());
	}

}