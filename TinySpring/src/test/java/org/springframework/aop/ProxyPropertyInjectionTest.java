package org.springframework.aop;

import org.springframework.testfixture.aop.WorldService;

import org.junit.Assert;
import org.junit.Test;

import org.springframework.context.support.ClassPathXmlApplicationContext;

/**
 * @author hch
 * @date 2026/9/22
 */
public class ProxyPropertyInjectionTest {

	@Test
	public void testPopulateProxyBeanWithPropertyValues() {
		ClassPathXmlApplicationContext applicationContext = new ClassPathXmlApplicationContext("classpath:aop/populate-proxy-bean-with-property-values.xml");

		try {
			WorldService worldService = applicationContext.getBean("worldService", WorldService.class);
			Assert.assertTrue(java.lang.reflect.Proxy.isProxyClass(worldService.getClass()));
			Assert.assertEquals("earth", worldService.getName());
		} finally {
			applicationContext.close();
		}
	}
}
