package org.springframework.beans.factory;

import org.junit.Assert;
import org.junit.Test;

import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.testfixture.beans.Car;

public class ValueAnnotationTest {

	@Test
	public void testValueAnnotation() throws Exception {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:beans/value-annotation.xml");

		Car car = applicationContext.getBean("car", Car.class);
		Assert.assertEquals("lamborghini", car.getBrand());
	}
}