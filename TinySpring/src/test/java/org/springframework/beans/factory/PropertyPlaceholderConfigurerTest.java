package org.springframework.beans.factory;

import org.junit.Assert;
import org.junit.Test;

import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.testfixture.beans.Car;

/**
 * @author hch
 * @date 2026/9/21
 */
public class PropertyPlaceholderConfigurerTest {

	@Test
	public void test() throws Exception {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:beans/property-placeholder-configurer.xml");

		Car car = applicationContext.getBean("car", Car.class);
		Assert.assertEquals("lamborghini", car.getBrand());
	}
}