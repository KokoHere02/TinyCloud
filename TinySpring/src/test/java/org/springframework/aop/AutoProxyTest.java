package org.springframework.aop;

import org.junit.Assert;
import org.junit.Test;

import org.springframework.context.support.ClassPathXmlApplicationContext;

/**
 * @author hch
 * @date 2026/9/22
 */
public class AutoProxyTest {

	@Test
	public void testPopulateProxyBeanWithPropertyValues() {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:aop/populate-proxy-bean-with-property-values.xml");

		//获取代理对象
		WorldService worldService = applicationContext.getBean("worldService", WorldService.class);
		worldService.explode();
		Assert.assertEquals("earth",worldService.getName());
	}
}