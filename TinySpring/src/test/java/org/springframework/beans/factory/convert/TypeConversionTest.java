package org.springframework.beans.factory.convert;

import java.time.LocalDate;

import org.junit.Assert;
import org.junit.Test;

import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.testfixture.beans.Car2;

/**
 * @author hch
 * @date 2026/9/22
 */
public class TypeConversionTest {

	@Test
	public void testConversionService() throws Exception {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:beans/type-conversion.xml");

		try {
			Car2 car = applicationContext.getBean("car2", Car2.class);
			Assert.assertEquals(1000000, car.getPrice());
			Assert.assertEquals(LocalDate.of(2021, 1, 1), car.getProduceDate());
		} finally {
			applicationContext.close();
		}
	}
}
