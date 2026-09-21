package org.springframework.beans.factory;

import org.junit.Assert;
import org.junit.Test;

import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.testfixture.beans.Car;

/**
 * @author hch
 * @date 2026/9/21
 */
public class PackageScanTest {

	@Test
	public void testScanPackage() throws Exception {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:beans/package-scan.xml");

		Car car = applicationContext.getBean("car", Car.class);
		Assert.assertNotNull(car);
	}
}