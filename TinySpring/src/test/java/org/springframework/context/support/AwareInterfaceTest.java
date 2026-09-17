package org.springframework.context.support;

import org.springframework.testfixture.beans.AwareService;

import org.junit.Assert;
import org.junit.Test;

import org.springframework.context.support.ClassPathXmlApplicationContext;

public class AwareInterfaceTest {

	@Test
	public void test() throws Exception {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:context/aware-interface.xml");
		AwareService helloService = applicationContext.getBean("helloService", AwareService.class);
		Assert.assertNotNull(helloService.getApplicationContext());
		Assert.assertNotNull(helloService.getBeanFactory());
	}
}