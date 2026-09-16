package org.springframework.beans;

import org.junit.Assert;
import org.junit.Test;

import org.springframework.context.support.ClassPathXmlApplicationContext;

public class AwareInterfaceTest {

	@Test
	public void test() throws Exception {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:spring2.xml");
		HelloService helloService = applicationContext.getBean("helloService", HelloService.class);
		Assert.assertNotNull(helloService.getApplicationContext());
		Assert.assertNotNull(helloService.getBeanFactory());
	}
}